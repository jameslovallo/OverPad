package com.example.model

const val MAX_CONTROL_ICONS = 4

enum class ControlIcon(val displayName: String) {
    AMMO_CLIP("Ammo Clip"),
    ARROW_DOWN("Arrow Down"),
    ARROW_LEFT("Arrow Left"),
    ARROW_RIGHT("Arrow Right"),
    ARROW_UP("Arrow Up"),
    AXE("Axe"),
    BACKPACK("Backpack"),
    BINOCULARS("Binoculars"),
    BOMB("Bomb"),
    BOOT("Boot"),
    BOW("Bow"),
    BREATH("Breath"),
    BULLET("Bullet"),
    CAMPFIRE("Campfire"),
    CAR("Car"),
    CHEST("Chest"),
    COIN("Coin"),
    CROSSHAIRS("Crosshairs"),
    CROUCH("Crouch"),
    CROWN("Crown"),
    DIAMOND("Diamond"),
    DOOR("Door"),
    EYE("Eye"),
    FIST("Fist"),
    FLAG("Flag"),
    FLASHLIGHT("Flashlight"),
    GAMEPAD("Gamepad"),
    GPS("GPS"),
    GRENADE("Grenade"),
    HAMMER("Hammer"),
    HEALTH_KIT("Health Kit"),
    HEART("Heart"),
    HELMET("Helmet"),
    HOME("Home"),
    HORSE("Horse"),
    JUMP("Jump"),
    KEY("Key"),
    KNIFE("Knife"),
    LADDER("Ladder"),
    LOCK("Lock"),
    MAP("Map"),
    MOLOTOV("Molotov"),
    PAW("Paw"),
    PHONE("Phone"),
    PHOTO("Photo"),
    PISTOL("Pistol"),
    POTION("Potion"),
    QUEST_MARKER("Quest Marker"),
    REFRESH("Refresh"),
    REFRESH_REVERSE("Refresh Reverse"),
    ROCKET("Rocket"),
    SAVE("Save"),
    SHIELD("Shield"),
    SKULL("Skull"),
    SPRINT("Sprint"),
    STAR("Star"),
    STEERING_WHEEL("Steering Wheel"),
    STOPWATCH("Stopwatch"),
    SWAP("Swap"),
    SWORD("Sword"),
    SYRINGE("Syringe"),
    TROPHY("Trophy"),
    USE("Use"),
    WINGSUIT("Wingsuit"),
    WRENCH("Wrench");

    companion object {
        fun alphabeticalOptions(): List<ControlIcon> =
            entries.sortedBy { it.displayName.lowercase() }
    }
}

/**
 * Returns the icons to show for a control, in the order they were selected.
 */
fun controlIconPair(
    first: ControlIcon?,
    second: ControlIcon?,
    third: ControlIcon? = null,
    fourth: ControlIcon? = null
): List<ControlIcon> =
    listOfNotNull(first, second, third, fourth).take(MAX_CONTROL_ICONS)

/**
 * Toggles [tapped] in the ordered selection.
 * Tapping a selected icon removes it. A new icon is added at the end.
 * When two icons are already selected, the oldest one is replaced.
 */
fun toggleControlIconSelection(
    current: List<ControlIcon>,
    tapped: ControlIcon,
    maxIcons: Int = MAX_CONTROL_ICONS
): List<ControlIcon> {
    val limit = maxIcons.coerceIn(1, MAX_CONTROL_ICONS)
    val distinct = current.distinct().take(limit)
    if (tapped in distinct) return distinct - tapped
    return (distinct + tapped).takeLast(limit)
}
