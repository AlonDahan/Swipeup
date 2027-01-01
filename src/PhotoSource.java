package app.swipeup;

import android.content.ContentResolver;
import android.graphics.*;
import android.media.ExifInterface;
import android.net.Uri;
import android.util.Size;
import java.io.*;

/** Decode from the media URI, never from the system's photo thumbnail cache. */
final class PhotoSource {
    final Bitmap pixels;
    final int width,height;
    PhotoSource(Bitmap pixels,Size size){
        this.pixels=pixels;
        width=size.getWidth();height=size.getHeight();
    }

    static PhotoSource read(ContentResolver resolver,Uri uri,int width,int height,boolean cover)throws IOException{
        Size[] original=new Size[1];
        Bitmap photo=ImageDecoder.decodeBitmap(ImageDecoder.createSource(resolver,uri),(decoder,info,source)->{
            original[0]=info.getSize();
            int w=original[0].getWidth(),h=original[0].getHeight();
            double sx=width/(double)w,sy=height/(double)h;
            double scale=Math.min(1,cover?Math.max(sx,sy):Math.min(sx,sy));
            int tw=Math.max(1,(int)Math.ceil(w*scale)),th=Math.max(1,(int)Math.ceil(h*scale));
            if(tw!=w||th!=h)decoder.setTargetSize(tw,th);
            if(cover&&(tw>width||th>height)){
                int left=Math.max(0,(tw-width)/2),top=Math.max(0,(th-height)/2);
                decoder.setCrop(new Rect(left,top,left+Math.min(tw,width),top+Math.min(th,height)));
            }
        });
        return new PhotoSource(photo,original[0]);
    }

    static Bitmap card(ContentResolver resolver,Library item,int w,int h,boolean cover)throws IOException{
        if(item.video)return resolver.loadThumbnail(item.uri,new Size(w,h),null);
        return read(resolver,item.uri,w,h,cover).pixels;
    }

    // A zoomed photo can exceed the GPU's texture limit. Only return the visible
    // tile. ImageDecoder also handles EXIF transformations in display coordinates.
    static Bitmap tile(ContentResolver resolver,Uri uri,int w,int h,Rect region,boolean nativeSize)throws IOException{
        if(nativeSize){
            try(InputStream metadata=resolver.openInputStream(uri)){
                if(metadata!=null && new ExifInterface(metadata).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,ExifInterface.ORIENTATION_NORMAL)==ExifInterface.ORIENTATION_NORMAL){
                    try(InputStream stream=resolver.openInputStream(uri)){
                        BitmapRegionDecoder decoder=BitmapRegionDecoder.newInstance(stream,false);
                        try{
                            if(decoder.getWidth()==w&&decoder.getHeight()==h){
                                Bitmap result=decoder.decodeRegion(region,null);
                                if(result!=null)return result;
                            }
                        }finally{decoder.recycle();}
                    }
                }
            }catch(IOException|RuntimeException unsupported){ /* Use the platform codec below. */ }
        }
        return ImageDecoder.decodeBitmap(ImageDecoder.createSource(resolver,uri),(decoder,info,source)->{
            if(!nativeSize)decoder.setTargetSize(w,h);
            decoder.setCrop(region);
        });
    }
}
