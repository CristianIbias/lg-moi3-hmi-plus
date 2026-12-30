SPEED CAMERAS FOR HMI+ 1.3  -  version 2.6
For SEAT/CUPRA with LG MOI3, HMI H42.325.153, firmware 1988 or 1989.
Tested in one SEAT with firmware 1989. Use at your own risk.

WHAT IT DOES
- Warns with a sound and on screen about fixed cameras, average speed zones and
  red-light cameras in Spain, Portugal and 26 more countries. No mobile cameras.
- Up to two sounds per speed camera, one per red-light camera.
- Uses the car language (the 14 languages of HMI+, otherwise English).
- With no camera nearby, the page shows your speed and, if your car provides it, the
  speed limit of the road. The limit can be wrong: road signs always come first.
- During a warning it shows the camera limit and your speed. Inside an average speed
  zone it shows your average instead.
- No phone or internet needed.

WHY IT WORKS BETTER IN SPAIN AND PORTUGAL
Spain and Portugal: the data includes the road leading to almost every camera. The
module knows if you are driving towards it, on your road and in your direction, and
how far it is. In average speed zones it shows your average.

Other countries: the data (OpenStreetMap) only has a point on the map. The module
warns when you get closer and the point is ahead of you. So there:
- It may warn about cameras for the opposite direction or on a parallel road.
- On sharp bends it may warn late or not at all.
- The distance is a straight line, not along the road.
- Average speed cameras are announced, but your average is not calculated.
- Many cameras have no speed limit in the data: the sign shows "!".
- The first warning depends on your speed: 800, 600 or 300 m.
- Some countries are well covered, others have very few cameras.
In simulation, using only the point, it warned on 98% of approaches to speed
cameras. It has not been tested on the road outside Spain.

Countries: Albania, Andorra, Austria, Belgium, Croatia, Czechia, Denmark, Estonia,
Finland, Hungary, Iceland, Ireland, Italy, Latvia, Lithuania, Luxembourg,
Netherlands, Norway, Poland, Romania, San Marino, Serbia, Slovakia, Slovenia,
Sweden and the United Kingdom (yards, no speed limits).
Not included: Germany and Switzerland, where these warnings are not allowed;
France, which only allows warning about zones, not the exact point; and countries
without data. Laws change: check them before using this in any country.

INSTALL (parked, engine off, screen on)
1. Copy radar-alert.jar to HMI+/modules on a USB stick with the full HMI+ 1.3
   package. HMI+/action.txt must say: install
2. System settings > HMI+ > Updates & information > check for a USB update.
3. It must list radar-alert as added, or as replaced if you had it. If you see
   anything else or an error, do NOT install.
4. Install, confirm, and leave the USB in until the unit has restarted.

TILE
Choose the "HMI Monitor" tile on the home screen and swipe to its second page.
HMI Monitor and Signal Scope must not be hidden in the HMI+ tile page settings.

CHOOSE THE SOUNDS (optional)
All warnings already come with a default sound, one of the car's own:
"Dynamic Function Blocking co-driver switch back".
If your car does not have it, the goodbye sound is used. You
only need these steps if you want a different one.
Copy one or more files from "Elegir sonidos" to HMI+/Radar on the USB:
  probar-sonidos.txt = main warning     probar-tramo.txt = average zone
  probar-cerca.txt = second warning     probar-semaforo.txt = red light
Park outdoors and insert the USB. A car sound plays every 7 seconds. Remove the
USB while the one you want is playing. Insert it again for the next file.
Delete the files when you finish.

UPDATE THE CAMERAS
Copy a new radares.bin to HMI+/Radar on the USB and insert it.

REMOVE
"Restore previous version" in Updates & information goes back to the version you
had before, which may be an older version of this module.

This is only an aid: cameras may be missing or misplaced. Always follow the road
signs. Code written by an AI (Claude) for a HMI+ user.
Data: atalaya-datos (DGT, SCT, local councils, ANSR and others) and
(c) OpenStreetMap contributors, ODbL 1.0. Tile based on HMI+,
Copyright (c) 2026 jilleb: https://github.com/jilleb/lg-moi3-hmi-plus
Personal, non-commercial use.
