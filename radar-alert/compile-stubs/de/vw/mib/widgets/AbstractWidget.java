package de.vw.mib.widgets;
public abstract class AbstractWidget implements de.vw.mib.widgets.models.WidgetModel { public boolean vis=true; public boolean inited,act; public void init(de.vw.mib.widgets.models.ViewModel v){inited=true;} public void activate(){act=true;} public boolean is_visible(){return vis;} public void set_visible(boolean b){vis=b;} }
