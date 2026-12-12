package com.meter.ng;

public final class SmsDataEvent {
    public final long dateMillis;
    public final String sender;
    public final String carrier;
    public final String snippet;
    public final long amountMB;
    public final long amountNaira;
    public final SmsClassifier.Kind kind;

    public SmsDataEvent(long dateMillis, String sender, String carrier, String snippet,
                        long amountMB, long amountNaira, SmsClassifier.Kind kind) {
        this.dateMillis = dateMillis;
        this.sender = sender;
        this.carrier = carrier;
        this.snippet = snippet;
        this.amountMB = amountMB;
        this.amountNaira = amountNaira;
        this.kind = kind == null ? SmsClassifier.Kind.OTHER : kind;
    }

    public boolean isPurchase() {
        return kind == SmsClassifier.Kind.PURCHASE;
    }

    public boolean isBalance() {
        return kind == SmsClassifier.Kind.BALANCE;
    }

    public boolean isPromo() {
        return kind == SmsClassifier.Kind.PROMO;
    }

    /** A purchase where the SMS gives a price but no data size (common with Airtel). */
    public boolean hasUnknownBundleSize() {
        return isPurchase() && amountMB <= 0;
    }
}
