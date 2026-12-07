package org.arena.update;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.concurrent.TimeUnit;

public final class UpdateStagingTest {
    private static int checks;
    private static void check(boolean ok){
        if(!ok)throw new AssertionError("check "+(checks+1));
        checks++;
    }
    private static Process spawn(String action,Path dir)throws IOException{
        return new ProcessBuilder(System.getProperty("java.home")+"/bin/java","-cp",
            System.getProperty("java.class.path"),UpdateStagingTest.class.getName(),action,
            dir.toString()).redirectErrorStream(true).start();
    }
    private static void child(Process p,int code)throws Exception{
        try{
            check(p.waitFor(12,TimeUnit.SECONDS));
            if(p.exitValue()!=code)throw new AssertionError(new String(p.getInputStream().readAllBytes()));
            check(p.exitValue()==code);
        }finally{
            if(p.isAlive())p.destroyForcibly();
        }
    }
    public static void main(String[] args)throws Exception{
        if(args.length==2){
            File dir=new File(args[1]);
            if("crash".equals(args[0])){
                UpdateStaging stage=UpdateStaging.open(dir);
                Files.write(stage.apk.toPath(),new byte[4096]);
                Runtime.getRuntime().halt(17); // no finally/close
            }
            try(UpdateStaging unused=UpdateStaging.open(dir)){System.exit(20);}
            catch(IOException expected){System.exit(21);}
        }
        Path dir=Files.createTempDirectory("arena-staging-test-");
        Path other=Files.write(dir.resolve("other-arena-cache.apk"),new byte[]{5,8});
        Path apk=dir.resolve("arena-incoming.apk");
        Path lock=dir.resolve("arena-incoming.lock");
        try{
            child(spawn("crash",dir),17);
            check(Files.size(apk)==4096);
            try(UpdateStaging first=UpdateStaging.open(dir.toFile())){
                check(first.apk.toPath().equals(apk)&&!Files.exists(apk));
                Files.write(apk,new byte[]{1,2,3});
                try(UpdateStaging ignored=UpdateStaging.open(dir.toFile())){
                    throw new AssertionError("second same-process staging must fail");
                }catch(IOException expected){check(Files.size(apk)==3);}
                child(spawn("busy",dir),21);
                check(Arrays.equals(Files.readAllBytes(apk),new byte[]{1,2,3}));
            }
            check(!Files.exists(apk));
            // A failure in the network/verify body must also release staging.
            try(UpdateStaging retry=UpdateStaging.open(dir.toFile())){
                Files.write(retry.apk.toPath(),new byte[]{6});
                throw new IllegalStateException("aborted transfer");
            }catch(IllegalStateException expected){check(!Files.exists(apk));}
            for(int i=0;i<4;i++){
                child(spawn("crash",dir),17);
                check(Files.size(apk)==4096);
            }
            try(UpdateStaging last=UpdateStaging.open(dir.toFile())){check(!last.apk.exists());}
            check(Files.size(lock)==0&&Arrays.equals(Files.readAllBytes(other),new byte[]{5,8}));
        }finally{
            Files.deleteIfExists(apk);
            Files.deleteIfExists(lock);
            Files.deleteIfExists(other);
            Files.delete(dir);
        }
        System.out.println(checks+" staging checks: locks, interrupted processes, strict cleanup");
    }
}
