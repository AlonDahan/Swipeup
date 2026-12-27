package app.swipeup;

import android.app.*;
import android.content.*;
import android.net.Uri;
import android.provider.MediaStore;
import android.widget.Toast;
import java.util.*;

/** A batch is an immutable selection, never rebuilt from current UI state after permission prompts. */
final class Batch {
    enum Action { COPY, MOVE, DELETE, CLEANUP }
    final Main screen;
    final Action action;
    final List<Library> selection;
    final ContentResolver resolver;
    final SharedPreferences prefs;
    static final int REQUEST=104;
    static final int LIMIT=500;
    private int index, done, existing, failed;
    private boolean retry;
    private Library.Catalog catalog;
    private final Map<Library,Uri> copies=new LinkedHashMap<>();
    private final Map<Library,String> hashes=new HashMap<>();
    private final boolean verifyCopies;
    private boolean removing(){return action==Action.DELETE || action==Action.CLEANUP;}

    Batch(Main screen, Action action, List<Library> items){
        this.screen=screen;
        this.action=action;
        this.selection=new ArrayList<>(items);
        resolver=screen.getContentResolver();
        prefs=screen.prefs;
        verifyCopies=action==Action.COPY && prefs.getBoolean(Review.CLEANUP,false);
    }

    void start(){
        Main.io.execute(()->{
            try{
                if(!removing())catalog=Library.scan(screen.getApplicationContext(),prefs);
                if(Library.MODERN && action!=Action.COPY){
                    List<Uri> uris=new ArrayList<>();
                    for(Library item:selection){
                        if(!valid(item)){
                            finish("Selection changed. Please review again.");
                            return;
                        }
                        uris.add(item.uri);
                    }
                    ask(removing() ? MediaStore.createTrashRequest(resolver,uris,true)
                                             : MediaStore.createWriteRequest(resolver,uris));
                }else run();
            }catch(Exception e){finish("Could not start. Check media access.");}
        });
    }

    private boolean valid(Library x){
        if(action==Action.CLEANUP){
            return prefs.getBoolean(Review.CLEANUP,false) && prefs.getInt(x.key,0)==Review.EXPORTED
                && x.safeToRemoveOriginal(resolver,copies.get(x),hashes.get(x));
        }
        boolean organize=action==Action.DELETE;
        return prefs.getInt(Review.key(x.key,organize),0)==Review.pending(organize)
            && x.unchanged(resolver);
    }

    private void ask(PendingIntent request){
        screen.runOnUiThread(()->{
            if(screen.isFinishing()||screen.isDestroyed())return;
            try{screen.startIntentSenderForResult(request.getIntentSender(),REQUEST,null,0,0,0);}
            catch(Exception e){finish("Permission request failed");}
        });
    }

    void result(boolean granted){
        if(!granted){finish("Canceled. Remaining selections saved.");return;}
        Main.io.execute(()->{
            if(Library.MODERN && removing()){
                // Android performs the trash operation as part of its confirmation.
                for(Library x:selection)record(x);
                finish(selection.size()+" moved to Trash");
            }else run();
        });
    }

    private void record(Library x){
        SharedPreferences.Editor editor=prefs.edit();
        boolean deleting=removing();
        String last=Review.last(deleting);
        if(x.key.equals(prefs.getString(last,"")))editor.remove(last);
        if(deleting){
            editor.remove(Review.key(x.key,true));
        }else{
            editor.putInt(x.key,Review.EXPORTED);
        }
        editor.apply();
    }

    private void run(){
        while(index<selection.size()){
            if(screen.isDestroyed()||screen.isFinishing())return;
            Library x=selection.get(index);
            try{
                if(!valid(x))throw new IllegalStateException();
                if(removing()){
                    // Android 10 lacks the trash API. Only the explicit permanent-delete dialog reaches here.
                    if(Library.MODERN || resolver.delete(x.uri,null,null)!=1)throw new IllegalStateException();
                    done++;
                }else{
                    if(catalog.uncertain.contains(x.bytes))throw new IllegalStateException();
                    String digest=Library.stream(resolver,x.uri,null);
                    if(catalog.stored.contains(digest))existing++;
                    else{
                        if(!x.unchanged(resolver))throw new IllegalStateException();
                        if(action==Action.COPY){
                            boolean verify=verifyCopies && !x.video;
                            Uri destination=x.copy(resolver,digest,verify);
                            if(Review.canOfferCleanup(verifyCopies,x.video,destination!=null,verify)){
                                copies.put(x,destination);
                                hashes.put(x,digest);
                            }
                        }else x.move(resolver);
                        catalog.stored.add(digest);
                        done++;
                    }
                }
                record(x);
            }catch(RecoverableSecurityException e){
                if(!Library.MODERN && !retry){
                    retry=true;
                    ask(e.getUserAction().getActionIntent());
                    return;
                }
                failed++;
            }catch(Exception e){failed++;}
            retry=false;
            index++;
        }
        String verb=action==Action.COPY?" copied":action==Action.MOVE?" moved":" deleted";
        String summary=done+verb+(existing>0?" · "+existing+" existing":"")+(failed>0?" · "+failed+" failed":"");
        if(action==Action.COPY && !copies.isEmpty())offerCleanup(summary);
        else finish(summary);
    }

    private void offerCleanup(String summary){
        screen.runOnUiThread(()->{
            if(screen.isFinishing() || screen.isDestroyed())return;
            if(!screen.resumed || !screen.cleanupEnabled()){
                finish(summary+" · Originals kept");
                return;
            }
            int n=copies.size();
            String consequence=Library.MODERN?"The originals will go to Android Trash."
                :"Android 10 will permanently delete the originals. This cannot be undone.";
            new AlertDialog.Builder(screen)
                .setTitle("Delete "+n+(n==1?" original photo?":" original photos?"))
                .setMessage(summary+"\n\nLocal copies verified in Pictures/Swipeup. Google Photos upload is not confirmed. "+consequence)
                .setOnCancelListener(d->finish("Originals kept"))
                .setNegativeButton("Keep originals",(d,i)->finish("Originals kept"))
                .setPositiveButton(Library.MODERN?"Delete originals":"Delete forever",(d,i)->{
                    if(screen.batch!=this)return;
                    Batch cleanup=new Batch(screen,Action.CLEANUP,new ArrayList<>(copies.keySet()));
                    cleanup.copies.putAll(copies);
                    cleanup.hashes.putAll(hashes);
                    screen.batch=cleanup;
                    screen.status.setText("Checking copies again…");
                    cleanup.start();
                }).show();
        });
    }

    private void finish(String message){
        screen.runOnUiThread(()->{
            if(screen.isDestroyed())return;
            screen.batch=null;
            Toast.makeText(screen,message,Toast.LENGTH_LONG).show();
            screen.refresh();
        });
    }
}
