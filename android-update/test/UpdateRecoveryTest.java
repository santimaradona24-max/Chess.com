package org.arena.update;
final class UpdateRecoveryTest {
    private static int cases;
    private static void yes(boolean condition){if(!condition)throw new AssertionError();cases++;}
    public static void main(String[] args){
        UpdateResult.RecoveryClock c=new UpdateResult.RecoveryClock();
        yes(c.shouldProbe(0)); yes(!c.absent(0));
        yes(!c.shouldProbe(999)); yes(c.shouldProbe(1000)); yes(!c.absent(1000));
        yes(c.shouldProbe(2000)); yes(!c.absent(2000));
        yes(c.shouldProbe(3000)); yes(c.absent(3000));
        c.reset(); yes(c.shouldProbe(3100)); yes(!c.absent(3100));
        c.present(); yes(c.shouldProbe(7000)); yes(!c.absent(7000));
        yes(!c.absent(9499)); yes(c.absent(9500));
        c.reset(); yes(c.shouldProbe(0)); yes(!c.absent(0));
        Object old=new Object(),fresh=new Object();
        yes(UpdateResult.matchesPrompt(12,12,old,old));
        yes(!UpdateResult.matchesPrompt(13,12,old,old));
        yes(!UpdateResult.matchesPrompt(12,12,fresh,old));
        yes(!UpdateResult.matchesPrompt(12,12,null,null));
        yes(!UpdateResult.matchesPrompt(-2,-2,old,old));
        System.out.println(cases+" update recovery timing and prompt guard checks passed");
    }
}
