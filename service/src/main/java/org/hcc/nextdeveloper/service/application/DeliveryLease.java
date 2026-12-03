package org.hcc.nextdeveloper.service.application;
/** Distinguishes interrupted work from operations still running in this API process. */
public final class DeliveryLease {
    public static final String OWNER=java.util.UUID.randomUUID().toString();
    private DeliveryLease() {}
}
