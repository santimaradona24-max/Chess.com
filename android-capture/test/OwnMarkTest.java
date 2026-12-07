package org.arena.capture;
public final class OwnMarkTest {
    private static void yes(boolean pass){if(!pass)throw new AssertionError();}
    public static void main(String[] args){
        OwnMark.Window shown=new OwnMark.Window(1050,-1);
        yes(!OwnMark.Window.NONE.includes(1100));
        yes(!shown.includes(1049));
        yes(shown.includes(1050));
        yes(shown.includes(1500));
        OwnMark.Window closed=shown.closedAt(1500);
        yes(closed.includes(1549));
        yes(!closed.includes(1551));
        yes(!closed.closedAt(1800).includes(1551));
        yes(OwnMark.mayKeep(1150,1190,1000,1680,1050));
        yes(!OwnMark.mayKeep(1150,1680,1000,1680,1050));
        yes(!OwnMark.mayKeep(1000,1190,1000,1680,1050));
        yes(!OwnMark.mayKeep(1150,1149,1000,1680,1050));
        yes(!OwnMark.mayKeep(1150,1190,1000,1680,-1));
        System.out.println("12 overlay lifetime checks passed");
    }
}
