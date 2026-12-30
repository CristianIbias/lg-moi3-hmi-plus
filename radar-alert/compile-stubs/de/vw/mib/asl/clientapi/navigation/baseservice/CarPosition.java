package de.vw.mib.asl.clientapi.navigation.baseservice;

public interface CarPosition { String getLatitude(); String getLongitude(); double getHeading(); boolean isLatitudeSet(); boolean isLongitudeSet(); boolean isHeadingSet(); }
