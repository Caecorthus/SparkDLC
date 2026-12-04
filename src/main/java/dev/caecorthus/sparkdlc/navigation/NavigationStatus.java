package dev.caecorthus.sparkdlc.navigation;

/** Owner-visible navigation state; ordinal order is the navigation wire contract. */
public enum NavigationStatus {
    OFF, SEARCHING, FOLLOWING, ARRIVED, PAUSED, NO_ROUTE, IDLE
}
