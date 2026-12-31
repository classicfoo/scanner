package com.classicfoo.scanner;
import java.util.*;
class SelectionOrderTest {
    static void ck(boolean b){if(!b)throw new AssertionError();}
    public static void main(String[] a){
        SelectionOrder<String> s=new SelectionOrder<>(3);
        ck(s.toggle("c"));ck(s.toggle("a"));ck(s.toggle("b"));ck(s.values().equals(List.of("c","a","b")));
        ck(s.number("a")==2);ck(!s.toggle("d"));ck(s.size()==3);
        ck(s.toggle("a"));ck(s.number("b")==2);ck(s.toggle("d"));ck(s.number("d")==3);
        ck(s.values().equals(List.of("c","b","d")));System.out.println("Multi-selection order, deselection and limit passed");
    }
}
