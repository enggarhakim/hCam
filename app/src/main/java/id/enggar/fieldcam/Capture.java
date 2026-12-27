package id.enggar.fieldcam;

import android.app.*;
import android.os.*;
import android.content.*;
import android.content.pm.ServiceInfo;
import android.hardware.camera2.*;
import android.media.MediaRecorder;
import android.net.Uri;
import android.provider.MediaStore;
import android.util.Size;
import android.view.Surface;
import java.util.*;

public class Capture extends Service {
    static volatile boolean active,mic,hd;
    static volatile long since;
    static volatile int count;
    static volatile String message="Siap merekam";
    static final String CHANNEL="capture";
    static long free(){return Environment.getExternalStorageDirectory().getUsableSpace();}
    static void channel(Context c){
        NotificationChannel ch=new NotificationChannel(CHANNEL,"Perekaman",NotificationManager.IMPORTANCE_DEFAULT);
        ch.setSound(null,null);
        c.getSystemService(NotificationManager.class).createNotificationChannel(ch);
    }
    static boolean visible(Context c){
        NotificationManager m=c.getSystemService(NotificationManager.class);
        return m.areNotificationsEnabled() && m.getNotificationChannel(CHANNEL).getImportance()!=0;
    }
    Handler worker;
    HandlerThread thread;
    CameraDevice camera;
    CameraCaptureSession session;
    MediaRecorder recorder;
    ParcelFileDescriptor file;
    Uri item;
    boolean recording,finished;
    int orientation;
    Size size;
    Notification notice(){
        PendingIntent stop=PendingIntent.getService(this,1,new Intent(this,Capture.class).setAction("STOP"),PendingIntent.FLAG_IMMUTABLE);
        PendingIntent open=PendingIntent.getActivity(this,2,new Intent(this,Main.class).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),PendingIntent.FLAG_IMMUTABLE);
        return new Notification.Builder(this,CHANNEL).setSmallIcon(R.drawable.status)
            .setContentTitle("FieldCam • "+message).setContentText(mic?"Kamera dan mikrofon":"Kamera tanpa audio")
            .setContentIntent(open).setOnlyAlertOnce(true).setOngoing(true)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .addAction(new Notification.Action.Builder(android.R.drawable.ic_media_pause,"Berhenti",stop).build()).build();
    }
    public IBinder onBind(Intent i){return null;}
    public void onCreate(){
        super.onCreate();channel(this);
        thread=new HandlerThread("FieldCam"); thread.start(); worker=new Handler(thread.getLooper());
    }
    public int onStartCommand(Intent i,int flags,int id){
        if(i==null || "STOP".equals(i.getAction())){worker.post(()->end("Sesi selesai"));return START_NOT_STICKY;}
        if(active)return START_NOT_STICKY;
        mic=i.getBooleanExtra("audio",false); hd=i.getBooleanExtra("hd",false);
        count=0; since=0; message="Menyiapkan kamera…"; active=true;
        try{
            int type=ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA;
            if(mic && Build.VERSION.SDK_INT>=30)type|=ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE;
            startForeground(7,notice(),type);
            worker.post(()->openCamera(i.getIntExtra("rotation",0)));
        }catch(Exception e){worker.post(()->end("Periksa izin kamera dan mikrofon"));}
        return START_NOT_STICKY;
    }
    void openCamera(int rotation){
        if(finished)return;
        try{
            CameraManager manager=getSystemService(CameraManager.class);
            for(String id:manager.getCameraIdList()){
                CameraCharacteristics c=manager.getCameraCharacteristics(id);
                if(!Integer.valueOf(CameraCharacteristics.LENS_FACING_BACK).equals(c.get(CameraCharacteristics.LENS_FACING)))continue;
                List<Size> options=Arrays.asList(c.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP).getOutputSizes(MediaRecorder.class));
                for(Size s:new Size[]{new Size(1920,1080),new Size(1280,720),new Size(640,480)}){
                    if((hd || s.getHeight()<=720) && options.contains(s)){size=s;break;}
                }
                if(size==null)continue;
                orientation=(c.get(CameraCharacteristics.SENSOR_ORIENTATION)-90*rotation+360)%360;
                manager.openCamera(id,new CameraDevice.StateCallback(){
                    public void onOpened(CameraDevice d){if(finished){d.close();return;}camera=d;clip();}
                    public void onDisconnected(CameraDevice d){end("Kamera terputus");d.close();}
                    public void onError(CameraDevice d,int code){end("Kamera tidak tersedia ("+code+")");d.close();}
                },worker);
                worker.postDelayed(check,1500); return;
            }
        }catch(Exception ignored){}
        end("Kamera belakang tidak tersedia");
    }
    Runnable check=new Runnable(){public void run(){
        if(finished)return;
        if(!visible(Capture.this)){end("Notifikasi dinonaktifkan");return;}
        if(free()<160000000){end("Ruang hampir habis");return;}
        worker.postDelayed(this,2000);
    }};
    void clip(){
        if(finished)return;
        try{
            if(free()<200000000){end("Ruang tidak cukup");return;}
            ContentValues values=new ContentValues();
            values.put("relative_path","Movies/FieldCam");
            values.put("_display_name","FieldCam_"+System.currentTimeMillis()+".mp4");
            values.put("mime_type","video/mp4");values.put("is_pending",1);
            item=getContentResolver().insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI,values);
            file=getContentResolver().openFileDescriptor(item,"rw");
            MediaRecorder r=new MediaRecorder();recorder=r;
            r.setOnErrorListener((obj,w,e)->worker.post(()->{if(obj==recorder)end("Gangguan perekaman");}));
            if(mic)r.setAudioSource(MediaRecorder.AudioSource.MIC);
            r.setVideoSource(MediaRecorder.VideoSource.SURFACE);
            r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);
            r.setVideoEncodingBitRate(size.getHeight()==1080?8000000:4000000);
            r.setVideoFrameRate(30);r.setVideoSize(size.getWidth(),size.getHeight());
            r.setVideoEncoder(MediaRecorder.VideoEncoder.H264);
            if(mic){r.setAudioEncodingBitRate(96000);r.setAudioSamplingRate(44100);r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC);}
            r.setOrientationHint(orientation);r.setOutputFile(file.getFileDescriptor());r.prepare();
            Surface target=r.getSurface();
            CaptureRequest.Builder req=camera.createCaptureRequest(CameraDevice.TEMPLATE_RECORD);
            req.addTarget(target);
            camera.createCaptureSession(Collections.singletonList(target),new CameraCaptureSession.StateCallback(){
                public void onConfigured(CameraCaptureSession s){
                    if(finished || recorder!=r){s.close();return;}
                    session=s;
                    try{
                        s.setRepeatingRequest(req.build(),null,worker);
                        r.start();recording=true;
                        if(since==0)since=SystemClock.elapsedRealtime();
                        message="● Merekam   •   "+size.getHeight()+"p";
                        getSystemService(NotificationManager.class).notify(7,notice());
                        worker.postDelayed(()->{
                            if(!finished && recorder==r){
                                message="Menyimpan klip…";
                                if(save())clip();else end("Klip gagal disimpan");
                            }
                        },300000);
                    }catch(Exception e){end("Gagal merekam. Coba mode 720p.");}
                }
                public void onConfigureFailed(CameraCaptureSession s){s.close();end("Konfigurasi kamera gagal");}
            },worker);
        }catch(Exception e){end("Gagal menyiapkan klip. Periksa izin dan ruang.");}
    }
    boolean save(){
        boolean ok=false;
        if(session!=null){try{session.stopRepeating();}catch(Exception ignored){}session.close();session=null;}
        if(recorder!=null){
            if(recording)try{recorder.stop();ok=true;}catch(Exception ignored){}
            recording=false;recorder.release();recorder=null;
        }
        if(file!=null){try{file.close();}catch(Exception ignored){}file=null;}
        if(item!=null){
            try{
                if(ok){
                    ContentValues ready=new ContentValues();ready.put("is_pending",0);
                    ok=getContentResolver().update(item,ready,null,null)==1;
                    if(ok)count++;
                }else getContentResolver().delete(item,null,null);
            }catch(Exception e){ok=false;}
            item=null;
        }
        return ok;
    }
    void end(String reason){
        if(finished)return;
        finished=true;worker.removeCallbacks(check);
        boolean had=recording;
        if(!save() && had)reason+=" • Klip terakhir gagal";
        if(camera!=null)camera.close();
        message=reason;
        stopForeground(STOP_FOREGROUND_REMOVE);stopSelf();
    }
    public void onDestroy(){
        worker.post(()->{end("Sesi dihentikan");active=false;thread.quitSafely();});
        super.onDestroy();
    }
}
