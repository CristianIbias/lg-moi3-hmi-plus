package de.vw.mib.rsi.access; import java.lang.annotation.*; @Retention(RetentionPolicy.RUNTIME) @Target(ElementType.METHOD) public @interface ReadResource { String service(); String resource(); }
