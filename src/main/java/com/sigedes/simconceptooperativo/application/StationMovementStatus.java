package com.sigedes.simconceptooperativo.application;

public enum StationMovementStatus {
    MOVED,
    MISSION_NOT_FOUND,
    STATION_NOT_FOUND,
    STATION_NOT_IN_MISSION,
    DESTINATION_OUT_OF_BOUNDS,
    DESTINATION_OCCUPIED,
    SAME_POSITION,
    PERSISTENCE_FAILED
}
