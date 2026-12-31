package com.classicfoo.scanner;
import java.util.*;
final class SelectionOrder<T>{
    private final LinkedHashSet<T> selected=new LinkedHashSet<>();
    final int limit;
    SelectionOrder(int limit){this.limit=limit;}
    boolean toggle(T item){if(selected.remove(item))return true;if(selected.size()>=limit)return false;selected.add(item);return true;}
    int size(){return selected.size();}
    int number(T item){int n=1;for(T x:selected){if(Objects.equals(x,item))return n;n++;}return 0;}
    ArrayList<T> values(){return new ArrayList<>(selected);}
}
