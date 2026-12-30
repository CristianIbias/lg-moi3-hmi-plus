package de.vw.mib.rsi;

public interface RsiProxyFactory { <T> T createRsiAccessProxy(Class<T> c); }
