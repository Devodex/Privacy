package com.privacyswitch.local;
import java.util.Set;
public final class Policy {
 private Policy(){}
 public static int desired(boolean inverse,Set<String> selected,String foreground){boolean match=foreground!=null&&selected.contains(foreground);return inverse?(match?0:1):(match?1:0);}
}
