package dev.codetabs.core;

import java.util.*;

/** Provider contract tests using synthetic PSI-like structures, independent of an IDE parser. */
public final class SemanticProviderTest {
    private static int assertions;
    private static void check(boolean condition,String message) {
        assertions++;
        if (!condition) throw new AssertionError(message);
    }
    private static final class Node implements SyntaxNode {
        final String lang,type;
        final int from,to;
        String name;
        Node parent;
        final List<Node> children=new ArrayList<Node>();
        final Map<String,Node> elements=new HashMap<String,Node>();
        final Map<String,String> values=new HashMap<String,String>();
        final Set<String> flags=new HashSet<String>();
        Node(String lang,String type,int from,int to,String name) {this.lang=lang;this.type=type;this.from=from;this.to=to;this.name=name;}
        Node add(Node n) {n.parent=this;children.add(n);return n;}
        Node element(String method,Node n) {elements.put(method,n);return add(n);}
        public String language(){return lang;}
        public boolean is(String t){return type.equals(t);}
        public String name(){return name;}
        public String string(String accessor){return values.get(accessor);}
        public boolean flag(String accessor){return flags.contains(accessor);}
        public SyntaxNode element(String accessor){return elements.get(accessor);}
        public SyntaxNode parent(){return parent;}
        public SyntaxNode firstChild(){return children.isEmpty()?null:children.get(0);}
        public SyntaxNode nextSibling(){if(parent==null)return null;int i=parent.children.indexOf(this)+1;return i<parent.children.size()?parent.children.get(i):null;}
        public int start(){return from;}
        public int end(){return to;}
        public int anchor(){return from;}
        public boolean same(SyntaxNode n){return this==n;}
    }
    private static final class Sample extends SemanticSource {
        final String text,language;
        Sample(String text,String language){super(text);this.text=text;this.language=language;}
        protected int line(int offset){int n=0;for(int i=0;i<offset;i++)if(text.charAt(i)=='\n')n++;return n;}
        Node node(String type,String fragment,String name){return node(type,fragment,name,0);}
        Node node(String type,String fragment,String name,int after){int from=text.indexOf(fragment,after);if(from<0)throw new AssertionError(fragment);return new Node(language,type,from,from+fragment.length(),name);}
        Node root(){return new Node(language,"File",0,text.length(),null);}
    }
    private static Symbol expect(SemanticProvider provider,Sample sample,Node node,String name,Symbol.Kind kind,boolean detail) {
        Symbol s=provider.read(node,sample);
        check(s!=null,"missing "+name);
        check(name.equals(s.name),"name "+name+" != "+s.name);
        check(s.kind==kind,"category "+name);
        check(s.detailedOnly==detail,"density "+name);
        check(s.startOffset==node.from && s.endOffset==node.to && s.offset>=node.from && s.offset<node.to,"coordinates "+name);
        check(s.line==sample.line(s.offset),"line "+name);
        return s;
    }
    private static void js() {
        JavaScriptProvider provider=new JavaScriptProvider();
        Sample s=new Sample("class Service { constructor() {} static create() {} #check() {} get value() {} }\n"+
            "export async function load() { function local() {} const inner = () => 1; const obj = { save() {} }; }\n"+
            "const init = () => 1; const named = function original() {}; const api = { save() {} };\n"+
            "items.map(function callback() {}); const plain = 2; // function fake() {}", "JavaScript");
        Node root=s.root();
        Node cls=root.add(s.node("JSClass","class Service { constructor() {} static create() {} #check() {} get value() {} }","Service"));
        expect(provider,s,cls,"Service",Symbol.Kind.TYPE,false);
        expect(provider,s,cls.add(s.node("JSFunction","constructor() {}","constructor")),"constructor()",Symbol.Kind.CONSTRUCTOR,false);
        expect(provider,s,cls.add(s.node("JSFunction","static create() {}","create")),"create()",Symbol.Kind.STATIC,false);
        expect(provider,s,cls.add(s.node("JSFunction","#check() {}","check")),"#check()",Symbol.Kind.PRIVATE,false);
        Symbol getter=expect(provider,s,cls.add(s.node("JSFunction","get value() {}","value")),"value()",Symbol.Kind.PUBLIC,false);
        check(getter.signature.indexOf("get value()")>=0,"getter preview");
        Node load=root.add(s.node("JSFunction","async function load() { function local() {} const inner = () => 1; const obj = { save() {} }; }","load"));
        expect(provider,s,load,"load()",Symbol.Kind.FUNCTION,false);
        expect(provider,s,load.add(s.node("JSFunction","function local() {}","local")),"local()",Symbol.Kind.FUNCTION,true);
        Node inner=load.add(s.node("JSVariable","inner = () => 1","inner"));
        inner.element("getInitializer",s.node("JSArrowFunction","() => 1",null,inner.from));
        expect(provider,s,inner,"inner()",Symbol.Kind.FUNCTION,true);
        Node obj=load.add(s.node("JSVariable","obj = { save() {} }","obj"));
        Node literal=obj.element("getInitializer",s.node("JSObjectLiteralExpression","{ save() {} }",null,obj.from));
        Node save=literal.add(s.node("JSProperty","save() {}","save",obj.from));
        save.element("getValue",s.node("JSFunction","save() {}","save",obj.from));
        expect(provider,s,save,"save()",Symbol.Kind.PUBLIC,true);
        check(provider.read(save.elements.get("getValue"),s)==null,"object method not duplicated");
        Node init=root.add(s.node("JSVariable","init = () => 1","init"));
        Node arrow=init.element("getInitializer",s.node("JSArrowFunction","() => 1",null,init.from));
        expect(provider,s,init,"init()",Symbol.Kind.FUNCTION,false);
        check(provider.read(arrow,s)==null,"arrow not duplicated");
        Node named=root.add(s.node("JSVariable","named = function original() {}","named"));
        Node original=named.element("getInitializer",s.node("JSFunctionExpression","function original() {}","original"));
        expect(provider,s,named,"named()",Symbol.Kind.FUNCTION,false);
        check(provider.read(original,s)==null,"named expression not duplicated");
        Node api=root.add(s.node("JSVariable","api = { save() {} }","api"));
        Node apiObject=api.element("getInitializer",s.node("JSObjectLiteralExpression","{ save() {} }",null,api.from));
        Symbol method=expect(provider,s,apiObject.add(s.node("JSFunction","save() {}","save",api.from)),"save()",Symbol.Kind.PUBLIC,false);
        check(method.signature.startsWith("api / "),"object preview context");
        check(provider.read(root.add(s.node("JSFunctionExpression","function callback() {}","callback")),s)==null,"anonymous or inline callback excluded");
        check(provider.read(root.add(s.node("JSVariable","plain = 2","plain")),s)==null,"ordinary variable excluded");
        check(provider.read(root.add(s.node("Comment","// function fake() {}",null)),s)==null,"comment excluded");
        check(provider.read(new Node("TypeScript","JSFunction",0,5,"test"),s)==null,"TypeScript remains outside provider");
        check(provider.read(new Node("JavaScript","JSFunction",-1,5,"test"),s)==null,"invalid range rejected");
    }
    private static Node rule(Sample s,Node parent,String fragment,String selector,int after) {
        Node rule=parent.add(s.node("CssRuleset",fragment,null,after));
        rule.element("getSelectorList",s.node("CssSelectorList",selector,null,rule.from));
        int brace=s.text.indexOf('{',rule.from);
        if(brace>=rule.from && brace<rule.to) rule.element("getBlock",new Node(s.language,"CssBlock",brace,rule.to,null));
        return rule;
    }
    private static Node directive(Sample s,Node parent,String fragment,String type,int blockStart) {
        Node n=parent.add(s.node(type,fragment,null));
        n.element("getBlock",new Node(s.language,"CssBlock",blockStart,n.to,null));
        return n;
    }
    private static void styles() {
        StylesheetProvider provider=new StylesheetProvider();
        for (String lang:new String[]{"CSS","SCSS"}) {
            Sample s=new Sample(".a, #b { color: red; &:hover { color: blue; } }\n@media (width > 1px) { .a { color: green; } }\n@keyframes fade { from { opacity: 0; } to { opacity: 1; } }\n@font-face { font-family: Demo; }\n@layer base;\n/* .fake {} */\n$var: 1;",lang);
            Node root=s.root();
            Node a=rule(s,root,".a, #b { color: red; &:hover { color: blue; } }",".a, #b",0);
            Symbol top=expect(provider,s,a,".a, #b",Symbol.Kind.SELECTOR,false);
            Node nested=rule(s,a.elements.get("getBlock"),"&:hover { color: blue; }","&:hover",a.from);
            Symbol child=expect(provider,s,nested,"&:hover",Symbol.Kind.SELECTOR,true);
            check(child.signature.contains(".a, #b"),"nested context");
            Node media=directive(s,root,"@media (width > 1px) { .a { color: green; } }","CssMediaRule",s.text.indexOf('{',s.text.indexOf("@media")));
            expect(provider,s,media,"@media (width > 1px)",Symbol.Kind.DIRECTIVE,false);
            Node conditional=rule(s,media.elements.get("getBlock"),".a { color: green; }",".a",media.from);
            expect(provider,s,conditional,".a",Symbol.Kind.SELECTOR,false);
            Node frames=directive(s,root,"@keyframes fade { from { opacity: 0; } to { opacity: 1; } }","CssKeyframesRule",s.text.indexOf('{',s.text.indexOf("@keyframes")));
            expect(provider,s,frames,"@keyframes fade",Symbol.Kind.ANIMATION,false);
            check(provider.read(rule(s,frames.elements.get("getBlock"),"from { opacity: 0; }","from",frames.from),s)==null,"no frame steps");
            Node font=directive(s,root,"@font-face { font-family: Demo; }","CssFontFace",s.text.indexOf('{',s.text.indexOf("@font-face")));
            expect(provider,s,font,"@font-face",Symbol.Kind.DIRECTIVE,false);
            check(provider.read(root.add(s.node("CssLayerRule","@layer base;",null)),s)==null,"statement rule excluded");
            check(provider.read(root.add(s.node("Comment","/* .fake {} */",null)),s)==null,"comment excluded");
            check(provider.read(root.add(s.node("SassScssVariable","$var: 1;","var")),s)==null,"variable excluded");
            check(provider.read(root.add(s.node("CssDeclaration","color: red;",null)),s)==null,"property excluded");
            Options options=new Options();options.privateMethods=false;options.types=false;options.detailed=false;
            check(options.includes(top)&&!options.includes(child),"density independent from PHP filters");
            check(options.includes(provider.read(media,s)),"directive not filtered as private");
        }
        Sample s=new Sample("@mixin center\n  display: flex\n@function spacing($n)\n  @return $n\n%base\n  color: red\n.card\n  $local: 1\n  &:hover\n    color: blue\n", "Sass");
        Node root=s.root();
        Node mixin=directive(s,root,"@mixin center\n  display: flex","SassScssMixinDeclaration",s.text.indexOf("  display"));
        expect(provider,s,mixin,"@mixin center",Symbol.Kind.MIXIN,false);
        Node fn=directive(s,root,"@function spacing($n)\n  @return $n","SassScssFunctionDeclaration",s.text.indexOf("  @return"));
        expect(provider,s,fn,"@function spacing($n)",Symbol.Kind.STYLE_FUNCTION,false);
        Node placeholder=rule(s,root,"%base\n  color: red","%base",0);
        expect(provider,s,placeholder,"%base",Symbol.Kind.PLACEHOLDER,false);
        Node card=rule(s,root,".card\n  $local: 1\n  &:hover\n    color: blue",".card",0);
        expect(provider,s,card,".card",Symbol.Kind.SELECTOR,false);
        expect(provider,s,rule(s,card,"&:hover\n    color: blue","&:hover",card.from),"&:hover",Symbol.Kind.SELECTOR,true);
        check(provider.read(card.add(s.node("SassScssVariable","$local: 1",null)),s)==null,"local variable excluded");
    }
    private static Node tag(Sample s,Node parent,String fragment,String name,String id,int after) {
        Node tag=parent.add(s.node("XmlTag",fragment,name,after));
        if(id!=null){
            String value="\""+id+"\"";
            Node attribute=tag.add(s.node("XmlAttribute","id="+value,"id",tag.from));
            attribute.element("getValueElement",s.node("XmlAttributeValue",value,null,attribute.from));
            attribute.values.put("getValue",id);
        }
        return tag;
    }
    private static void html(){
        HtmlProvider provider=new HtmlProvider();
        Sample s=new Sample("<main id=\"root\"><div id=\"item\"></div><span id=\"item\"></span><div class=\"fake\"></div><section id=\"{{ dynamic }}\"></section><input id=\"\"><script>function init(){}</script><style>.a{}</style></main>","HTML");
        Node root=s.root(),main=tag(s,root,s.text,"main","root",0);
        Symbol container=expect(provider,s,main,"#root",Symbol.Kind.SECTION,false);
        Symbol div=expect(provider,s,tag(s,main,"<div id=\"item\"></div>","div","item",0),"#item",Symbol.Kind.SECTION,true);
        Symbol span=expect(provider,s,tag(s,main,"<span id=\"item\"></span>","span","item",0),"#item",Symbol.Kind.SECTION,true);
        check(div.offset!=span.offset,"duplicate IDs stay distinct");
        check(provider.read(tag(s,main,"<div class=\"fake\"></div>","div",null,0),s)==null,"class only excluded");
        expect(provider,s,tag(s,main,"<section id=\"{{ dynamic }}\"></section>","section","{{ dynamic }}",0),"section",Symbol.Kind.SECTION,false);
        check(provider.read(tag(s,main,"<input id=\"\">","input","",0),s)==null,"empty ID excluded");
        Symbol script=expect(provider,s,tag(s,main,"<script>function init(){}</script>","script",null,0),"script",Symbol.Kind.SECTION,false);
        expect(provider,s,tag(s,main,"<style>.a{}</style>","style",null,0),"style",Symbol.Kind.SECTION,false);
        int start=s.text.indexOf("function init");
        Node js=new Node("JavaScript","JSFunction",start,start+"function init(){}".length(),"init");
        Symbol embedded=expect(new JavaScriptProvider(),s,js,"init()",Symbol.Kind.FUNCTION,false);
        check(MarkerLayout.active(Arrays.asList(container,script,embedded),start+2)==embedded,"mixed-language inner active");
        check(MarkerLayout.active(Arrays.asList(container,script,embedded),script.offset)==script,"script opening active");
        check(MarkerLayout.layout(Arrays.asList(container,div,span,script,embedded),1,20,17).get(0).symbols.size()==5,"same-line symbols individually grouped");
        check(provider.read(new Node("XML","XmlTag",0,s.text.length(),"main"),s)==null,"generic XML excluded");
    }
    private static void options(){
        Options o=new Options();check(o.detailed,"Detailed default");Options copy=o.copy();copy.detailed=false;
        check(!o.same(copy)&&o.detailed&&!copy.copy().detailed,"density copy and equality");
        Symbol php=new Symbol("test()",Symbol.Kind.PRIVATE,3,20,0,"private function test()");
        Symbol mixin=new Symbol("@mixin test",Symbol.Kind.MIXIN,0,0,20,0,"@mixin test",false);
        copy.privateMethods=false;copy.types=false;
        check(!copy.includes(php)&&copy.includes(mixin),"filter isolation");
        check(MarkerLayout.active(Arrays.asList(new Symbol("outer",Symbol.Kind.SECTION,0,0,100,0,"",false),new Symbol("inner",Symbol.Kind.FUNCTION,20,10,50,0,"",false)),15).name.equals("inner"),"containment independent of navigation anchor");
    }
    public static int run(){assertions=0;js();styles();html();options();return assertions;}
    public static void main(String[] args){System.out.println("Semantic provider tests passed ("+run()+" assertions).");}
}
