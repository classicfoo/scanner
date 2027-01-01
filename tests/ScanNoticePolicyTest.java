package com.classicfoo.scanner;
class ScanNoticePolicyTest{
    static void ck(boolean b){if(!b)throw new AssertionError();}
    public static void main(String[] args){
        ck(ScanNoticePolicy.notifyOutcome(false,false,true));
        ck(!ScanNoticePolicy.notifyOutcome(true,false,true));
        ck(ScanNoticePolicy.notifyOutcome(false,false,false));
        ck(!ScanNoticePolicy.notifyOutcome(false,true,false));
        System.out.println("Background ready/error notices and cancellation silence passed");
    }
}
