package org.arena.update;
import java.net.URI;
import java.security.MessageDigest;
public class UpdatePolicyTest {
    static final String HOST="updates.example.invalid", PKG="org.arena.app";
    static final String SHA="aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa";
    static URI good=URI.create("https://"+HOST+"/arena.apk");
    static void check(boolean ok){if(!ok)throw new AssertionError();}
    public static void main(String[] args)throws Exception{
        check(UpdatePolicy.offered(good,HOST,PKG,PKG,10,11,4000,SHA));
        check(!UpdatePolicy.offered(good,HOST,PKG,PKG,11,11,4000,SHA));
        check(!UpdatePolicy.offered(good,HOST,PKG,PKG,12,11,4000,SHA));
        check(!UpdatePolicy.offered(good,HOST,PKG,"another.app",10,11,4000,SHA));
        check(!UpdatePolicy.offered(good,HOST,PKG,PKG,10,11,UpdatePolicy.MAX_BYTES+1,SHA));
        check(!UpdatePolicy.offered(good,HOST,PKG,PKG,10,11,4000,"invalid"));
        for(String u:new String[]{"http://"+HOST+"/apk","https://"+HOST+".evil.invalid/apk",
                "https://other@"+HOST+"/apk","https://"+HOST+":8443/apk","https://"+HOST+"/apk#fragment"})
            check(!UpdatePolicy.trustedUrl(URI.create(u),HOST));
        check(UpdatePolicy.validManifest(good,HOST,PKG,PKG,11,4000,SHA));
        check(!UpdatePolicy.validManifest(good,HOST,PKG,PKG,11,0,SHA));
        check(!UpdatePolicy.validManifest(good,HOST,PKG,PKG,11,4000,"bad"));
        check(!UpdatePolicy.validManifest(good,HOST,PKG,PKG,0,4000,SHA));
        check(!UpdatePolicy.validManifest(URI.create("https://bad.invalid/app.apk"),HOST,PKG,PKG,11,4000,SHA));
        byte[] digest=MessageDigest.getInstance("SHA-256").digest(new byte[]{3,4});
        check(UpdatePolicy.sameSha(UpdatePolicy.hex(digest),digest));
        check(!UpdatePolicy.sameSha(SHA,digest));
        System.out.println("18 update policy checks passed");
    }
}

