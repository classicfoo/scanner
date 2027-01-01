package com.classicfoo.scanner;
final class ScanNoticePolicy {
    static boolean notifyOutcome(boolean focused,boolean stoppedByUser,boolean ready){
        return !focused&&(ready||!stoppedByUser);
    }
}
