package dev.codetabs.ide;

import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.command.CommandProcessor;
import com.intellij.openapi.editor.*;
import com.intellij.openapi.editor.event.*;
import com.intellij.openapi.editor.ex.EditorEx;
import com.intellij.openapi.editor.markup.*;
import com.intellij.openapi.progress.ProcessCanceledException;
import com.intellij.openapi.project.Project;
import dev.codetabs.core.MarkerLayout;
import dev.codetabs.core.MinimapLayout;
import dev.codetabs.core.Options;
import dev.codetabs.core.Symbol;
import javax.swing.*;
import java.awt.*;
import java.awt.event.*;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

final class CodeTabsPanel extends JComponent {
    private static final int LABEL_WIDTH = 138, COMPACT_WIDTH = 27, TOP = 4, BADGE = 17;
    private static final int MAX_SCAN_LENGTH = 1200000;
    private final EditorEx editor;
    private final Document document;
    private final Project project;
    private Options options;
    private List<Symbol> symbols = Collections.emptyList(), filtered = Collections.emptyList();
    private List<MarkerLayout.Group> groups = Collections.emptyList();
    private BufferedImage overview;
    private Color background, foreground;
    private long renderedStamp = Long.MIN_VALUE;
    private int scanGeneration, retries;
    private boolean closed, busy, dirty = true, dragging;
    private boolean renderFailed, markerRail;
    private int lastHeight, lastWidth;
    private RangeHighlighter flash;
    private final Timer scanTimer, flashTimer, themeTimer;
    private final DocumentListener changes = new DocumentListener() {
        public void beforeDocumentChange(DocumentEvent event) { }
        public void documentChanged(DocumentEvent event) {
            scanGeneration++; retries=0; dirty=true; renderedStamp=Long.MIN_VALUE;
            symbols=Collections.emptyList(); filter(); clearFlash(); scanTimer.restart(); repaint();
        }
    };
    private final CaretListener caret = new CaretListener() {
        public void caretPositionChanged(CaretEvent event) { repaint(); }
        public void caretAdded(CaretEvent event) { repaint(); }
        public void caretRemoved(CaretEvent event) { repaint(); }
    };
    private final VisibleAreaListener scroll = new VisibleAreaListener() {
        public void visibleAreaChanged(VisibleAreaEvent event) { repaint(); }
    };
    CodeTabsPanel(EditorEx initialEditor, Options initialOptions) {
        this.editor=initialEditor;
        this.document=initialEditor.getDocument();
        this.project=initialEditor.getProject();
        this.options=initialOptions.copy();
        setOpaque(true); setFocusable(true); setToolTipText("CodeTabs");
        setName("CodeTabs navigation");
        scanTimer=new Timer(240,new ActionListener(){public void actionPerformed(ActionEvent e){scan();}}); scanTimer.setRepeats(false);
        flashTimer=new Timer(700,new ActionListener(){public void actionPerformed(ActionEvent e){clearFlash();}}); flashTimer.setRepeats(false);
        themeTimer=new Timer(900,new ActionListener(){public void actionPerformed(ActionEvent e){
            if (!isShowing() || closed) return;
            Color bg=editor.getColorsScheme().getDefaultBackground(), fg=editor.getColorsScheme().getDefaultForeground();
            if (!bg.equals(background) || !fg.equals(foreground)) {renderedStamp=Long.MIN_VALUE; repaint();}
        }});
        MouseAdapter mouse=new MouseAdapter(){
            public void mousePressed(MouseEvent e){
                if (e.isPopupTrigger()) {context(e);return;}
                if (!SwingUtilities.isLeftMouseButton(e)) return;
                MarkerLayout.Group group=hit(e.getX(),e.getY());
                if (group!=null) { if(group.symbols.size()==1) navigate(group.symbols.get(0)); else menu(group,e.getX(),e.getY()); return; }
                if(mapHit(e.getX(),e.getY())){dragging=true; scrollTo(e.getY());}
            }
            public void mouseDragged(MouseEvent e){if(dragging)scrollTo(e.getY());}
            public void mouseReleased(MouseEvent e){dragging=false;if(e.isPopupTrigger())context(e);}
            public void mouseMoved(MouseEvent e){setCursor(hit(e.getX(),e.getY())!=null||mapHit(e.getX(),e.getY())?Cursor.getPredefinedCursor(Cursor.HAND_CURSOR):Cursor.getDefaultCursor());}
            public void mouseWheelMoved(MouseWheelEvent e){editor.getScrollingModel().scrollVertically(Math.max(0,editor.getScrollingModel().getVerticalScrollOffset()+e.getWheelRotation()*editor.getLineHeight()*3));}
        };
        addMouseListener(mouse);addMouseMotionListener(mouse);addMouseWheelListener(mouse);
        getInputMap(WHEN_FOCUSED).put(KeyStroke.getKeyStroke(KeyEvent.VK_ENTER,0),"symbols");
        getActionMap().put("symbols",new AbstractAction(){public void actionPerformed(ActionEvent e){if(!filtered.isEmpty())showSymbols(filtered,getWidth()/2,TOP);}});
        updateSize();
    }
    void start(){document.addDocumentListener(changes);editor.getCaretModel().addCaretListener(caret);editor.getScrollingModel().addVisibleAreaListener(scroll);scanTimer.start();themeTimer.start();}
    void updateOptions(Options next){options=next.copy();filter();updateSize();renderedStamp=Long.MIN_VALUE;revalidate();repaint();}
    private void updateSize(){
        int width=MinimapLayout.panelWidth(options.minimap,options.width,markerRail,options.expanded?LABEL_WIDTH:COMPACT_WIDTH);
        if(!isPreferredSizeSet() || getPreferredSize().width!=width){
            setPreferredSize(new Dimension(width,1));revalidate();
        }
    }
    private int mapWidth(){return options.minimap?options.width:0;}
    private int mapHeight(){return MinimapLayout.contentHeight(document.getLineCount(),Math.max(0,getHeight()-TOP*2));}
    private int markerHeight(){return options.minimap?mapHeight():Math.max(0,getHeight()-TOP*2);}
    private boolean mapHit(int x,int y){return options.minimap&&x>=0&&x<mapWidth()&&y>=TOP&&y<TOP+mapHeight();}
    private void scan(){
        if(closed||editor.isDisposed()||project.isDisposed()||busy||!dirty)return;
        if(document.getTextLength()>MAX_SCAN_LENGTH){dirty=false;symbols=Collections.emptyList();filter();repaint();return;}
        busy=true;final int generation=scanGeneration;final long stamp=document.getModificationStamp();
        ApplicationManager.getApplication().executeOnPooledThread(new Runnable(){public void run(){
            final List<Symbol>[] result=new List[1];
            try {ApplicationManager.getApplication().runReadAction(new Runnable(){public void run(){
                if(!project.isDisposed()&&document.getModificationStamp()==stamp)result[0]=new SymbolScanner().scan(project,document);
            }});} catch(ProcessCanceledException ignored){} catch(RuntimeException failure){com.intellij.openapi.diagnostic.Logger.getInstance(CodeTabsPanel.class).warn("Unable to read document structure",failure);}
            catch(LinkageError failure){com.intellij.openapi.diagnostic.Logger.getInstance(CodeTabsPanel.class).warn("Document structure API unavailable",failure);}
            finally {SwingUtilities.invokeLater(new Runnable(){public void run(){
                busy=false;if(closed||editor.isDisposed()||project.isDisposed())return;
                if(generation!=scanGeneration||stamp!=document.getModificationStamp()){scanTimer.restart();return;}
                if(result[0]==null){if(++retries<=10)scanTimer.restart();else{dirty=false;filter();repaint();}return;}
                symbols=result[0];dirty=false;filter();repaint();
            }});}
        }});
    }
    private void filter(){
        List<Symbol> visible=new ArrayList<Symbol>();
        for(Symbol s:symbols)if((options.privateMethods||s.kind!=Symbol.Kind.PRIVATE)&&(options.types||s.kind!=Symbol.Kind.TYPE))visible.add(s);
        filtered=visible;groups=Collections.emptyList();
        // Retain the previous rail during a pending rescan to avoid editor width flicker.
        if(!dirty || !filtered.isEmpty()) markerRail=!filtered.isEmpty();
        updateSize();
    }
    private Color blend(Color a,Color b,double t){return new Color((int)(a.getRed()*(1-t)+b.getRed()*t),(int)(a.getGreen()*(1-t)+b.getGreen()*t),(int)(a.getBlue()*(1-t)+b.getBlue()*t));}
    private boolean dark(){return background.getRed()*0.299+background.getGreen()*0.587+background.getBlue()*0.114<140;}
    private Color symbolColor(Symbol.Kind kind){
        switch(kind){
            case TYPE:return new Color(126,83,185);
            case CONSTRUCTOR:return new Color(32,119,119);
            case PRIVATE:return new Color(151,101,32);
            case PROTECTED:return new Color(158,74,97);
            case STATIC:return new Color(51,119,76);
            case FUNCTION:return new Color(94,103,124);
            case SECTION:return new Color(85,114,130);
            default:return new Color(55,106,176);
        }
    }
    protected void paintComponent(Graphics raw){
        super.paintComponent(raw);if(closed||editor.isDisposed()||getHeight()<2||getWidth()<1)return;
        Graphics2D g=(Graphics2D)raw.create();
        try{
            Color bg=editor.getColorsScheme().getDefaultBackground(),fg=editor.getColorsScheme().getDefaultForeground();
            if(!bg.equals(background)||!fg.equals(foreground)){background=bg;foreground=fg;renderedStamp=Long.MIN_VALUE;}
            g.setColor(background);g.fillRect(0,0,getWidth(),getHeight());
            g.setColor(blend(background,foreground,.17));g.drawLine(0,0,0,getHeight());
            int height=mapHeight(),lines=document.getLineCount(),mw=mapWidth();
            if(mw>0&&height>0){
                long stamp=document.getModificationStamp();
                if((overview==null&&!renderFailed)||lastWidth!=mw||lastHeight!=height||renderedStamp!=stamp){
                    try{overview=MinimapRenderer.render(editor,mw,height,background,blend(background,foreground,.72));renderFailed=false;}
                    catch(RuntimeException ex){overview=null;renderFailed=true;}
                    catch(LinkageError ex){overview=null;renderFailed=true;}
                    lastWidth=mw;lastHeight=height;renderedStamp=stamp;
                }
                if(overview!=null)g.drawImage(overview,0,TOP,null);
                Rectangle area=editor.getScrollingModel().getVisibleArea();
                int first=editor.xyToLogicalPosition(new Point(0,Math.max(0,area.y))).line;
                int last=editor.xyToLogicalPosition(new Point(0,Math.max(0,area.y+area.height-1))).line;
                if(MinimapLayout.needsViewport(first,last,lines)){
                    int y1=TOP+MinimapLayout.rowStart(first,lines,height);
                    int end=TOP+MinimapLayout.rowEnd(last,lines,height);
                    int h=Math.min(TOP+height-y1,Math.max(1,end-y1));
                    Color tint=dark()?new Color(153,183,237):new Color(65,104,166);
                    g.setColor(new Color(tint.getRed(),tint.getGreen(),tint.getBlue(),42));g.fillRect(1,y1,mw-2,h);
                    g.setColor(blend(background,tint,.72));g.drawRect(1,y1,mw-3,Math.max(0,h-1));
                }
            }
            groups=MarkerLayout.layout(filtered,lines,markerHeight(),BADGE);
            Symbol active=MarkerLayout.active(filtered,editor.getCaretModel().getOffset());
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
            g.setFont(new Font(Font.SANS_SERIF,Font.PLAIN,11));
            for(MarkerLayout.Group group:groups){
                Symbol first=group.symbols.get(0);boolean selected=group.symbols.contains(active);
                int x=mw+1,y=TOP+group.top,w=getWidth()-x-3,h=group.height;
                if(w<3)continue;
                Polygon shape=new Polygon(new int[]{x,x+7,x+w,x+w,x+7},new int[]{y+h/2,y,y,y+h-1,y+h-1},5);
                Color c=symbolColor(first.kind);g.setColor(selected?c:blend(c,background,.12));g.fillPolygon(shape);
                if(selected){g.setColor(dark()?new Color(230,236,250):new Color(34,44,66));g.drawPolygon(shape);}
                String label=group.symbols.size()>1?(options.expanded?group.symbols.size()+" symbols  ›":String.valueOf(group.symbols.size())):options.expanded?first.name:"";
                if(!label.isEmpty()){
                    g.setColor(Color.WHITE);FontMetrics fm=g.getFontMetrics();int available=w-11;
                    while(label.length()>1&&fm.stringWidth(label)>available)label=label.substring(0,label.length()-1);
                    if(options.expanded&&group.symbols.size()==1&&!label.equals(first.name)){while(label.length()>0&&fm.stringWidth(label+"…")>available)label=label.substring(0,label.length()-1);label+="…";}
                    g.drawString(label,x+8,y+(h-fm.getHeight())/2+fm.getAscent());
                }
            }
        }finally{g.dispose();}
    }
    private MarkerLayout.Group hit(int x,int y){if(!markerRail||x<mapWidth()||x>=getWidth())return null;for(MarkerLayout.Group group:groups)if(y>=TOP+group.top&&y<TOP+group.top+group.height)return group;return null;}
    public String getToolTipText(MouseEvent e){
        MarkerLayout.Group group=hit(e.getX(),e.getY());
        if(group==null)return mapHit(e.getX(),e.getY())?"Click or drag to scroll — line "+(1+MinimapLayout.lineForY(e.getY()-TOP,document.getLineCount(),mapHeight())):null;
        if(group.symbols.size()>1)return group.symbols.size()+" declarations — click to choose";
        Symbol s=group.symbols.get(0);return options.preview?"<html><b>"+escape(s.name)+"</b> — line "+(s.line+1)+"<br>"+escape(s.signature)+"</html>":s.name+" — line "+(s.line+1);
    }
    private static String escape(String s){return s.replace("&","&amp;").replace("<","&lt;").replace(">","&gt;");}
    private void menu(MarkerLayout.Group group,int x,int y){showSymbols(group.symbols,x,y);}
    private void showSymbols(List<Symbol> items,int x,int y){
        final JList list=new JList(items.toArray());list.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);list.setSelectedIndex(0);
        list.setCellRenderer(new DefaultListCellRenderer(){public Component getListCellRendererComponent(JList l,Object v,int i,boolean s,boolean f){Symbol symbol=(Symbol)v;return super.getListCellRendererComponent(l,symbol.name+"   ·   "+(symbol.line+1),i,s,f);}});
        final JPopupMenu popup=new JPopupMenu();JScrollPane pane=new JScrollPane(list);pane.setPreferredSize(new Dimension(245,Math.min(260,Math.max(26,items.size()*22+5))));popup.add(pane);
        final Runnable choose=new Runnable(){public void run(){Symbol s=(Symbol)list.getSelectedValue();popup.setVisible(false);if(s!=null)navigate(s);}};
        list.addMouseListener(new MouseAdapter(){public void mouseClicked(MouseEvent e){int i=list.locationToIndex(e.getPoint());if(i>=0&&list.getCellBounds(i,i).contains(e.getPoint()))choose.run();}});
        list.getInputMap().put(KeyStroke.getKeyStroke(KeyEvent.VK_ENTER,0),"navigate");list.getActionMap().put("navigate",new AbstractAction(){public void actionPerformed(ActionEvent e){choose.run();}});
        popup.show(this,Math.max(0,Math.min(x,getWidth()-10)),Math.max(0,y));list.requestFocusInWindow();
    }
    private void context(MouseEvent e){
        JPopupMenu menu=new JPopupMenu();
        JCheckBoxMenuItem mini=new JCheckBoxMenuItem("Show minimap",options.minimap), names=new JCheckBoxMenuItem("Show method names",options.expanded);
        mini.addActionListener(new ActionListener(){public void actionPerformed(ActionEvent e){Options o=Settings.load();o.minimap=!o.minimap;Settings.save(o);}});
        names.addActionListener(new ActionListener(){public void actionPerformed(ActionEvent e){Options o=Settings.load();o.expanded=!o.expanded;Settings.save(o);}});
        menu.add(mini);menu.add(names);menu.addSeparator();
        JMenuItem hide=new JMenuItem("Hide CodeTabs");hide.addActionListener(new ActionListener(){public void actionPerformed(ActionEvent e){Options o=Settings.load();o.enabled=false;Settings.save(o);}});menu.add(hide);menu.show(this,e.getX(),e.getY());
    }
    private void scrollTo(int y){
        int height=mapHeight();if(height<=0)return;
        int line=MinimapLayout.lineForY(y-TOP,document.getLineCount(),height);
        Point target=editor.logicalPositionToXY(new LogicalPosition(line,0));
        editor.getScrollingModel().scrollVertically(Math.max(0,target.y-editor.getScrollingModel().getVisibleArea().height/2));
    }
    private void navigate(final Symbol symbol){
        if(closed||dirty||editor.isDisposed()||!symbols.contains(symbol))return;
        CommandProcessor.getInstance().executeCommand(project,new Runnable(){public void run(){
            try{Class<?> history=Class.forName("com.intellij.openapi.fileEditor.impl.IdeDocumentHistory");Object h=history.getMethod("getInstance",Project.class).invoke(null,project);history.getMethod("includeCurrentCommandAsNavigation").invoke(h);}catch(Exception ignored){}
            editor.getFoldingModel().runBatchFoldingOperation(new Runnable(){public void run(){
                for(int i=0;i<20;i++){FoldRegion region=editor.getFoldingModel().getCollapsedRegionAtOffset(symbol.offset);if(region==null)break;region.setExpanded(true);}
            }});
            editor.getCaretModel().moveToOffset(Math.min(document.getTextLength(),symbol.offset));
            editor.getScrollingModel().scrollToCaret(ScrollType.CENTER);editor.getContentComponent().requestFocusInWindow();
            clearFlash();TextAttributes attr=new TextAttributes();attr.setBackgroundColor(blend(background,symbolColor(symbol.kind),.22));
            flash=editor.getMarkupModel().addLineHighlighter(symbol.line,HighlighterLayer.SELECTION-1,attr);flashTimer.restart();repaint();
        }},"Navigate to "+symbol.name,null);
    }
    private void clearFlash(){if(flash!=null&&!editor.isDisposed()&&flash.isValid()){editor.getMarkupModel().removeHighlighter(flash);}flash=null;}
    void close(){closed=true;scanTimer.stop();flashTimer.stop();themeTimer.stop();clearFlash();document.removeDocumentListener(changes);editor.getCaretModel().removeCaretListener(caret);editor.getScrollingModel().removeVisibleAreaListener(scroll);ToolTipManager.sharedInstance().unregisterComponent(this);overview=null;symbols=Collections.emptyList();filtered=Collections.emptyList();groups=Collections.emptyList();}
}
