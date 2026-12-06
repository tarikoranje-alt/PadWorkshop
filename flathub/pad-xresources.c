/* "xrdb -query" yerine: X kaynak veritabanini yazar (Xft.dpi buradan okunur).
   Flatpak calisma ortaminda xrdb yok; bu kucuk arac yalnizca libX11 ister. */
#include <stdio.h>
#include <X11/Xlib.h>

int main(void) {
    Display *d = XOpenDisplay(NULL);
    if (!d) return 1;
    const char *s = XResourceManagerString(d);
    if (s) fputs(s, stdout);
    XCloseDisplay(d);
    return 0;
}
