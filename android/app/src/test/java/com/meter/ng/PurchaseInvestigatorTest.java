package com.meter.ng;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;

import java.util.Arrays;
import java.util.Collections;

import org.junit.Test;

public class PurchaseInvestigatorTest {
    private static final long HOUR = 3_600_000L;

    private static SmsDataEvent purchase(long time, String carrier, long mb, long naira) {
        return new SmsDataEvent(time, carrier, carrier, "bought", mb, naira,
                SmsClassifier.Kind.PURCHASE);
    }

    private static SmsDataEvent balance(long time, String carrier, long mb) {
        return new SmsDataEvent(time, carrier, carrier, "balance", mb, 0,
                SmsClassifier.Kind.BALANCE);
    }

    @Test
    public void anchorsOnMatchingPurchaseAndCoversNextMorning() {
        long day = UsageWindow.atStartOfDay(2026, 12, 10);
        SmsDataEvent bought = purchase(day + 9 * HOUR, "Airtel", 0, 1234);
        SmsDataEvent after = balance(day + 26 * HOUR, "Airtel", 1536);
        PurchaseInvestigator.Plan plan = PurchaseInvestigator.plan(
                Arrays.asList(bought, after), "Airtel", 1234, 4096, day, true, day + 1000);
        assertNotNull(plan.purchase);
        assertEquals(bought, plan.purchase);
        assertEquals(bought.dateMillis, plan.startMillis);
        assertEquals(UsageWindow.nextDay(day) + 12 * HOUR, plan.endMillis);
        assertEquals(1, plan.balancesAfter.size());
        assertEquals(4096L, plan.claimedMB);
    }

    @Test
    public void amountMismatchFallsBackToDate() {
        long day = UsageWindow.atStartOfDay(2026, 12, 10);
        SmsDataEvent bought = purchase(day + 9 * HOUR, "Airtel", 0, 1000);
        PurchaseInvestigator.Plan plan = PurchaseInvestigator.plan(
                Collections.singletonList(bought), "Airtel", 1234, 0, day, false, day + 1000);
        assertNotNull(plan.purchase);
    }

    @Test
    public void noPurchaseStillBuildsWindowFromTargetDay() {
        long day = UsageWindow.atStartOfDay(2026, 12, 10);
        PurchaseInvestigator.Plan plan = PurchaseInvestigator.plan(
                Collections.emptyList(), "Airtel", 1234, 4096, day, true, day + 1000);
        assertNull(plan.purchase);
        assertEquals(day, plan.startMillis);
        assertEquals(UsageWindow.nextDay(day) + 12 * HOUR, plan.endMillis);
    }

    @Test
    public void ignoresBalanceBeforePurchase() {
        long day = UsageWindow.atStartOfDay(2026, 12, 10);
        SmsDataEvent bought = purchase(day + 20 * HOUR, "Airtel", 0, 1234);
        SmsDataEvent before = balance(day + 5 * HOUR, "Airtel", 3000);
        SmsDataEvent after = balance(day + 26 * HOUR, "Airtel", 1536);
        PurchaseInvestigator.Plan plan = PurchaseInvestigator.plan(
                Arrays.asList(before, bought, after), "Airtel", 1234, 4096, day, true, day + 1000);
        assertEquals(1, plan.balancesAfter.size());
        assertEquals(after, plan.balancesAfter.get(0));
    }
}
