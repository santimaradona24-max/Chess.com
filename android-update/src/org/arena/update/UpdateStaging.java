package org.arena.update;

import java.io.Closeable;
import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.channels.FileLock;
import java.nio.channels.OverlappingFileLockException;

/** Owns one expendable update download, including across process restarts. */
final class UpdateStaging implements Closeable {
    private static boolean held;
    private final RandomAccessFile guard;
    private boolean closed;
    final File apk;
    private UpdateStaging(RandomAccessFile guard,File apk){
        this.guard=guard;this.apk=apk;
    }
    static synchronized UpdateStaging open(File cache)throws IOException{
        // With POSIX locks a second fd closed in this process can release the
        // first fd's lock. Reject nested calls before opening another fd.
        if(held)throw new IOException("Update staging already in use");
        File file=new File(cache,"arena-incoming.apk");
        // Lock a separate, stable inode. Never unlink the lock file while in use.
        RandomAccessFile guard=new RandomAccessFile(new File(cache,"arena-incoming.lock"),"rw");
        boolean opened=false;
        try{
            FileLock lock;
            try{lock=guard.getChannel().tryLock();}
            catch(OverlappingFileLockException busy){lock=null;}
            if(lock==null)throw new IOException("Update staging already in use");
            if(file.exists()&&!file.delete())throw new IOException("Cannot clear interrupted download");
            opened=true;held=true;
            return new UpdateStaging(guard,file);
        }finally{
            if(!opened)guard.close();
        }
    }
    @Override public void close(){
        synchronized(UpdateStaging.class){
            if(closed)return;
            closed=true;
            try{
                // open() will reclaim it if this process dies, or cleanup fails.
                apk.delete();
            }catch(SecurityException ignored){}
            finally{
                try{guard.close();}
                catch(IOException ignored){}
                finally{held=false;}
            }
        }
    }
}
