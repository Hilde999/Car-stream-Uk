package uk.co.carstream.app;

import android.app.PendingIntent;
import android.content.Intent;
import androidx.media3.common.AudioAttributes;
import androidx.media3.common.C;
import androidx.media3.common.MediaItem;
import androidx.media3.common.MediaMetadata;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.session.LibraryResult;
import androidx.media3.session.MediaLibraryService;
import androidx.media3.session.MediaSession;
import com.google.common.collect.ImmutableList;
import com.google.common.util.concurrent.Futures;
import com.google.common.util.concurrent.ListenableFuture;
import java.util.ArrayList;
import java.util.List;

public final class RadioService extends MediaLibraryService {
    private MediaLibrarySession session;
    private ExoPlayer player;
    private static final String ROOT="radio-root";
    private static final String[][] STATIONS={
        {"lbc","LBC London","News & conversation","https://media-ssl.musicradio.com/LBCLondon"},
        {"lbcnews","LBC News","Rolling news","https://media-ssl.musicradio.com/LBCNewsUK"},
        {"heart","Heart UK","Pop music","https://media-ssl.musicradio.com/HeartUK"},
        {"classic","Classic FM","Classical music","https://media-ssl.musicradio.com/ClassicFM"},
        {"virgin","Virgin Radio UK","Music & entertainment","https://virgin.live.stream.broadcasting.news/stream"}
    };
    private static MediaItem root(){return new MediaItem.Builder().setMediaId(ROOT).setMediaMetadata(new MediaMetadata.Builder().setTitle("UK live radio").setIsBrowsable(true).setIsPlayable(false).setMediaType(MediaMetadata.MEDIA_TYPE_FOLDER_RADIO_STATIONS).build()).build();}
    private static MediaItem station(String[] s){return new MediaItem.Builder().setMediaId(s[0]).setUri(s[3]).setMediaMetadata(new MediaMetadata.Builder().setTitle(s[1]).setArtist(s[2]).setIsBrowsable(false).setIsPlayable(true).setMediaType(MediaMetadata.MEDIA_TYPE_RADIO_STATION).build()).build();}
    static MediaItem byId(String id){for(String[] s:STATIONS)if(s[0].equals(id))return station(s);return null;}
    @Override public void onCreate(){
        super.onCreate();
        player=new ExoPlayer.Builder(this).build();
        player.setAudioAttributes(new AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(),true);
        player.setHandleAudioBecomingNoisy(true);
        player.setTrackSelectionParameters(player.getTrackSelectionParameters().buildUpon().setTrackTypeDisabled(C.TRACK_TYPE_VIDEO,true).build());
        PendingIntent pi=PendingIntent.getActivity(this,0,new Intent(this,MainActivity.class),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
        session=new MediaLibrarySession.Builder(this,player,new MediaLibrarySession.Callback(){
            @Override public ListenableFuture<LibraryResult<MediaItem>> onGetLibraryRoot(MediaLibrarySession s,MediaSession.ControllerInfo c,LibraryParams p){return Futures.immediateFuture(LibraryResult.ofItem(root(),p));}
            @Override public ListenableFuture<LibraryResult<MediaItem>> onGetItem(MediaLibrarySession s,MediaSession.ControllerInfo c,String id){MediaItem m=ROOT.equals(id)?root():byId(id);return Futures.immediateFuture(m==null?LibraryResult.ofError(androidx.media3.session.SessionError.ERROR_BAD_VALUE):LibraryResult.ofItem(m,null));}
            @Override public ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> onGetChildren(MediaLibrarySession s,MediaSession.ControllerInfo c,String id,int page,int size,LibraryParams p){
                if(!ROOT.equals(id)||page<0||size<=0)return Futures.immediateFuture(LibraryResult.ofError(androidx.media3.session.SessionError.ERROR_BAD_VALUE));
                long offset=(long)page*size;int start=(int)Math.min(STATIONS.length,offset),end=(int)Math.min(STATIONS.length,offset+size);List<MediaItem> list=new ArrayList<>();for(int i=start;i<end;i++)list.add(station(STATIONS[i]));return Futures.immediateFuture(LibraryResult.ofItemList(list,p));
            }
            @Override public ListenableFuture<List<MediaItem>> onAddMediaItems(MediaSession s,MediaSession.ControllerInfo c,List<MediaItem> items){List<MediaItem> out=new ArrayList<>();for(MediaItem m:items){MediaItem known=byId(m.mediaId);if(known!=null)out.add(known);}return Futures.immediateFuture(out);}
        }).setSessionActivity(pi).build();
    }
    @Override public MediaLibrarySession onGetSession(MediaSession.ControllerInfo controllerInfo){return session;}
    @Override public void onDestroy(){if(session!=null){session.release();session=null;}if(player!=null){player.release();player=null;}super.onDestroy();}
}
