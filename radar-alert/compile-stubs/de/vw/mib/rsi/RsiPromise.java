package de.vw.mib.rsi;

public interface RsiPromise<T> { RsiPromise<Void> thenAccept(java.util.function.Consumer<? super T> c); RsiPromise<T> onError(java.util.function.Consumer<Exception> c); }
