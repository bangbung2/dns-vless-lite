package id.dns.vlesslite;
import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import java.io.File;
import java.io.FileNotFoundException;
/** Minimal provider so the system package installer can read the downloaded APK. */
public final class UpdateProvider extends ContentProvider {
 @Override public boolean onCreate(){return true;}
 @Override public Cursor query(Uri uri,String[] projection,String selection,String[] selectionArgs,String order){return null;}
 @Override public String getType(Uri uri){return null;}
 @Override public Uri insert(Uri uri,ContentValues values){return null;}
 @Override public int delete(Uri uri,String selection,String[] selectionArgs){return 0;}
 @Override public int update(Uri uri,ContentValues values,String selection,String[] selectionArgs){return 0;}
 @Override public ParcelFileDescriptor openFile(Uri uri,String mode)throws FileNotFoundException{
  File base=getContext()==null?null:getContext().getExternalFilesDir(null);
  File f=base==null?new File(uri.getLastPathSegment()):new File(base,uri.getLastPathSegment());
  if(!f.exists()||!f.isFile())throw new FileNotFoundException(uri.getLastPathSegment());
  return ParcelFileDescriptor.open(f,ParcelFileDescriptor.MODE_READ_ONLY);
 }
}
