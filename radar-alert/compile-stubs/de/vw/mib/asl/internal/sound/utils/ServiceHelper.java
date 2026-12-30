package de.vw.mib.asl.internal.sound.utils;
import de.vw.mib.asl.clientapi.*; import de.vw.mib.asl.framework.api.framework.*;
public class ServiceHelper { public static Services services; public static ASLClientAPIRegistry registry; public static Services getServices() { return services; } public static ASLClientAPIRegistry getASLClientAPIRegistry() { return registry; } }
