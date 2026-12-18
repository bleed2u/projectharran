package dev.parkour;

public enum ParkourState {
    NONE, SLIDE, VAULT, CLIMB, HANG, PULLUP, WALLRUN, ROLL, SWING;

    /** Состояния, в которых тело держится за стену или блок. */
    public boolean offGround() {
        return this == VAULT || this == CLIMB || this == HANG || this == PULLUP || this == WALLRUN || this == SWING;
    }
}
