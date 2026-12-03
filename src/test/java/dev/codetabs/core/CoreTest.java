package dev.codetabs.core;

import dev.codetabs.ide.ViewToolbarTest;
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
        check(MinimapLayout.contentHeight(27,900)==81,"short template stays compact");
        check(MinimapLayout.contentHeight(1,900)==3,"single line stays compact");
        check(MinimapLayout.contentHeight(0,900)==3,"empty document geometry");
        check(MinimapLayout.contentHeight(3000,900)==900,"large file fills overview");
        check(MinimapLayout.contentHeight(Integer.MAX_VALUE,900)==900,"overflow safe");
        check(MinimapLayout.contentHeight(27,0)==0,"zero available height");
        for(int line=0;line<27;line++){
            int start=MinimapLayout.rowStart(line,27,81), end=MinimapLayout.rowEnd(line,27,81);
            check(start==line*3 && end==start+3,"short row bounds "+line);
            for(int y=start;y<end;y++)check(MinimapLayout.lineForY(y,27,81)==line,"short row hit "+y);
        }
        for(int line=0;line<27;line++){
            int start=MinimapLayout.rowStart(line,27,55), end=MinimapLayout.rowEnd(line,27,55);
            for(int y=start;y<end;y++)check(MinimapLayout.lineForY(y,27,55)==line,"uneven row hit "+y);
        }
        check(MinimapLayout.rowEnd(2999,3000,900)==900,"dense last row ends inside image");
        check(MinimapLayout.lineForY(0,3000,900)==0,"dense first navigation");
        check(MinimapLayout.lineForY(899,3000,900)==2999,"dense last navigation");
        check(MinimapLayout.lineForY(-2,27,81)==0,"navigation clamp low");
        check(MinimapLayout.lineForY(999,27,81)==26,"navigation clamp high");
        check(!MinimapLayout.needsViewport(0,26,27),"fully visible template has no overlay");
        check(!MinimapLayout.needsViewport(0,0,1),"single line has no overlay");
        check(MinimapLayout.needsViewport(0,10,27),"partial viewport at top");
        check(MinimapLayout.needsViewport(8,26,27),"partial viewport at bottom");
        check(MinimapLayout.panelWidth(true,84,false,138)==84,"template has no empty label rail");
        check(MinimapLayout.panelWidth(true,84,true,138)==222,"class retains expanded labels");
        check(MinimapLayout.panelWidth(true,84,true,27)==111,"compact labels retained");
        check(MinimapLayout.panelWidth(false,84,true,138)==138,"markers only");
        check(MinimapLayout.panelWidth(false,84,false,138)==0,"no minimap or markers leaves no panel");
        copy=defaults.copy();copy.bookmarks=false;
        check(defaults.bookmarks&&!copy.bookmarks&&!defaults.same(copy),"bookmarks preference independent");
        check(!copy.copy().bookmarks&&copy.same(copy.copy()),"hidden bookmarks copied");
        check(MinimapLayout.controlPanelWidth(0)==24,"hidden views retain controls");
        check(MinimapLayout.controlPanelWidth(27)==27,"compact markers retain narrow rail");
        check(MinimapLayout.controlPanelWidth(84)==84,"minimap has no extra rail");
        check(MinimapLayout.controlHeight(24)==72,"vertical controls fit collapsed rail");
        check(MinimapLayout.controlHeight(71)==72,"narrow controls stack");
        check(MinimapLayout.controlHeight(72)==24,"wide controls fit one row");
        check(MinimapLayout.contentHeight(27,900-24-8)==81,"toolbar preserves compact template geometry");
        check(MinimapLayout.contentHeight(3000,900-24-8)==868,"large overview excludes toolbar");
        System.out.println("Core tests passed ("+assertions+" assertions).");
        System.setProperty("java.awt.headless", "true");
        System.out.println("Toolbar tests passed ("+ViewToolbarTest.run()+" assertions).");
    }
}
