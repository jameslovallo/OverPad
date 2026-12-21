package com.example.model

enum class ControlIcon(val displayName: String) {
    AMMO_CLIP("Ammo Clip"),
    ARROW_DOWN("Arrow Down"),
    ARROW_LEFT("Arrow Left"),
    ARROW_RIGHT("Arrow Right"),
    ARROW_UP("Arrow Up"),
    AXE("Axe"),
    BACKPACK("Backpack"),
    BOW("Bow"),
    BULLET("Bullet"),
    CAR("Car"),
    CROSSHAIRS("Crosshairs"),
    FIST("Fist"),
    GRENADE("Grenade"),
    HORSE("Horse"),
    KNIFE("Knife"),
    MOLOTOV("Molotov"),
    PAW("Paw"),
    SWORD("Sword"),
    TOUCH_INTERACT("Touch / Interact");

    companion object {
        fun alphabeticalOptions(): List<ControlIcon> =
            entries.sortedBy { it.displayName.lowercase() }
    }
}
