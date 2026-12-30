package de.vw.mib.rsi.access;
import java.lang.annotation.*;
@Retention(RetentionPolicy.RUNTIME) public @interface SearchForElement { String service(); String resource(); String[] propertySearch(); }
