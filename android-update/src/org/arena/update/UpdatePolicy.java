package org.arena.update;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Locale;

public final class UpdatePolicy {
    public static final long MAX_BYTES=96L*1024*1024;
    static boolean trustedUrl(URI u,String host){
        return u!=null&&u.isAbsolute()&&"https".equalsIgnoreCase(u.getScheme())
            &&host!=null&&host.equalsIgnoreCase(u.getHost())
            &&u.getUserInfo()==null&&u.getFragment()==null
            &&(u.getPort()==-1||u.getPort()==443);
    }
    static boolean offered(URI u,String host,String expectedPackage,String offeredPackage,
                           long installed,long next,long size,String sha){
        return installed>=1&&next>installed&&validManifest(u,host,expectedPackage,offeredPackage,next,size,sha);
    }
    static boolean validManifest(URI u,String host,String expectedPackage,String offeredPackage,
                                 long version,long size,String sha){
        return trustedUrl(u,host)&&expectedPackage!=null&&!expectedPackage.isEmpty()
            &&expectedPackage.equals(offeredPackage)&&version>=1&&size>0&&size<=MAX_BYTES
            &&sha!=null&&sha.matches("[0-9a-fA-F]{64}");
    }
    static String hex(byte[] input){
        final char[] symbols="0123456789abcdef".toCharArray();
        char[] text=new char[input.length*2];
        for(int i=0;i<input.length;i++){
            int b=input[i]&255;text[2*i]=symbols[b>>>4];text[2*i+1]=symbols[b&15];
        }
        return new String(text);
    }
    static boolean sameSha(String expected,byte[] actual){
        return expected!=null&&actual!=null&&MessageDigest.isEqual(
            expected.toLowerCase(Locale.ROOT).getBytes(StandardCharsets.US_ASCII),
            hex(actual).getBytes(StandardCharsets.US_ASCII));
    }
}

