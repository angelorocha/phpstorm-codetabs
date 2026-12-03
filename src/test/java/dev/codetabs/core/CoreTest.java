package dev.codetabs.core;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public final class CoreTest {
    private static int assertions;
    private static void check(boolean condition, String name) {
        assertions++;
        if (!condition) throw new AssertionError(name);
    }
    private static Symbol symbol(String name, int line, int start, int end) {
        return new Symbol(name, Symbol.Kind.PUBLIC, start, end, line, name);
    }
    public static void main(String[] args) {
        check(MarkerLayout.yForLine(0,100,501)==0,"first line");
        check(MarkerLayout.yForLine(99,100,501)==500,"last line");
        check(MarkerLayout.yForLine(400,100,501)==500,"clamp high");
        check(MarkerLayout.yForLine(-2,100,501)==0,"clamp low");
        check(MarkerLayout.yForLine(0,1,1)==0,"single line");
        check(MarkerLayout.lineForY(500,100,501)==99,"inverse last line");
        check(MarkerLayout.lineForY(-30,100,501)==0,"inverse clamp");
        for(int line=0;line<100;line++)check(MarkerLayout.lineForY(MarkerLayout.yForLine(line,100,501),100,501)==line,"round trip "+line);
        Symbol a=symbol("a()",0,0,30), b=symbol("b()",1,30,50), c=symbol("c()",99,50,70);
        List<MarkerLayout.Group> groups=MarkerLayout.layout(Arrays.asList(a,b,c),100,300,17);
        check(groups.size()==2,"collision grouping");
        check(groups.get(0).symbols.equals(Arrays.asList(a,b)),"group order");
        check(groups.get(1).top+groups.get(1).height<=300,"bottom clamp");
        check(MarkerLayout.layout(Arrays.asList(a,b,c),100,4,17).size()==1,"tiny viewport");
        check(MarkerLayout.layout(Collections.<Symbol>emptyList(),100,300,17).isEmpty(),"no symbols");
        check(MarkerLayout.layout(Arrays.asList(a,b),100,0,17).isEmpty(),"zero height");
        Symbol type=new Symbol("A",Symbol.Kind.TYPE,0,100,0,"class A");
        check(MarkerLayout.active(Arrays.asList(type,a,b,c),34)==b,"innermost method");
        check(MarkerLayout.active(Arrays.asList(type,a,b,c),90)==type,"class fallback");
        check(MarkerLayout.active(Arrays.asList(type,a,b,c),100)==null,"outside range");
        Options defaults=new Options(), copy=defaults.copy();
        check(defaults.same(copy),"settings copy");copy.minimap=false;check(!defaults.same(copy)&&defaults.minimap,"settings independent");
        System.out.println("Core tests passed ("+assertions+" assertions).");
    }
}
