package fr.thegostsniperfr.arffornia.sound;

/** Every sound of the mod by its name in {@code sounds.json}, free of registries. Synthesised in Arffornia_Assets {@code tools/sounds}. */
public enum ArfSound {
    DELIVERY_CLUNK("rocket.delivery_clunk"),
    PUMP_LOOP("rocket.pump_loop"),
    VENT("rocket.vent"),
    COUNTDOWN_TICK("rocket.countdown_tick"),
    HORN("rocket.horn"),
    IGNITION("rocket.ignition"),
    ROAR_NEAR("rocket.roar_near"),
    ROAR_DEEP("rocket.roar_deep"),
    ROAR_CRACKLE("rocket.roar_crackle"),
    ROAR_FAR("rocket.roar_far"),
    SEPARATION("rocket.separation"),
    SONIC_KNOCK("rocket.sonic_knock"),
    RELIGHT("rocket.relight"),
    ARMS_MOVE("rocket.arms_move"),
    ARMS_CLOSE("rocket.arms_close"),
    METAL_CATCH("rocket.metal_catch"),
    COOLDOWN_TICKS("rocket.cooldown_ticks"),
    SMELTER_IDLE("machine.smelter_idle"),
    SMELTER_START("machine.smelter_start"),
    SMELTER_WORKING("machine.smelter_working"),
    SMELTER_STOP("machine.smelter_stop"),
    ASSEMBLER_IDLE("machine.assembler_idle"),
    ASSEMBLER_START("machine.assembler_start"),
    ASSEMBLER_WORKING("machine.assembler_working"),
    ASSEMBLER_STOP("machine.assembler_stop");

    private final String path;

    ArfSound(String path) {
        this.path = path;
    }

    public String path() {
        return path;
    }
}
