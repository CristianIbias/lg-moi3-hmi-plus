package de.vw.mib.asl.clientapi.navigation.baseservice;

public interface NavigationBaseServiceAPI extends de.vw.mib.asl.clientapi.ASLClientAPI { Attributes attributes();
 interface Attributes { int CarPosition = 7; CarPosition getCarPosition(); boolean isCarPositionValid(); void subscribe(Listener l, int i); }
 interface Listener { void updateCarPosition(boolean v, CarPosition p); abstract class Adapter implements Listener { public Adapter() {} public void updateCarPosition(boolean v, CarPosition p) {} } } }
