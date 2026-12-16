package dev.parkour;

public interface ParkourHolder {
    ParkourState parkour$getState();
    void parkour$setState(ParkourState state);
    /** Следующее падение (в ближайшие полсекунды) гасится кувырком. */
    void parkour$armRoll();
}
