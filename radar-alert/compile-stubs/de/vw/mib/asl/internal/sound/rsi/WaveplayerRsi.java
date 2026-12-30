package de.vw.mib.asl.internal.sound.rsi;
import de.vw.mib.rsi.RsiPromise; import de.vw.mib.asl.internal.sound.rsi.resource.*;
public interface WaveplayerRsi { RsiPromise<Waveplayer> getWaveplayerHmi(); RsiPromise<de.vw.mib.rsi.XResource<Wavefile>> getWavefilesByProperties(String[] p); RsiPromise<Void> playToneSingle(String id, Wavefile f, Connection c); }
