package com.lifora.app.shots

/**
 * Phones and tablets every screen is checked on: sizes (dp), densities and orientation.
 * Robolectric qualifiers: https://robolectric.org/device-configuration/
 */
enum class Device(val qualifiers: String) {
    SMALL_320("w320dp-h568dp-port-xhdpi"),
    GALAXY_360("w360dp-h780dp-port-xxhdpi"),
    PIXEL_412("w412dp-h915dp-port-420dpi"),
    FONT_LARGE_360("w360dp-h780dp-port-xxhdpi"), // with fontScale 1.3 (set in the harness)
    FOLD_673("w673dp-h841dp-port-420dpi"),
    TABLET_800("w800dp-h1280dp-port-xhdpi"),
    LAND_851("w851dp-h393dp-land-440dpi"),
}
