package com.nasrotech.exposphere.models;

/** Outcome of sending the acknowledgement again: sent, or not (development mode or failure; see the message). */
public record ResendResult(boolean sent) {
}
