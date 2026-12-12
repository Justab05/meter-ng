package com.meter.ng;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;

import org.junit.Test;

public class SmsClassifierTest {

    // Sample MTN purchase confirmations (activation + price + expiry).
    private static final String MTN_PURCHASE_1 =
            "Activation of 1GB+1.5mins Daily Plan at N450 was successful and expires on "
                    + "12/12/2026 07:45:16. Data: 1GB @ N0.48/MB (Local), Voice: 1.5 mins "
                    + "(N9.99 @ 13k/sec) Local. Reply with R100 to this SMS to auto-renew.";
    private static final String MTN_PURCHASE_2 =
            "Activation of 2GB Daily Plan at N600 was successful and expires on "
                    + "12/12/2026 13:40:21. Data: 2GB @ N0.19/MB (Local). Reply with R150.";

    // Sample MTN balance snapshots. Both end with promo/marketing text.
    private static final String MTN_BALANCE_1 =
            "Your Balances Are: Daily Bundle: 0.00MB till 13-12-2026 07:12:43, Weekly Bundle: "
                    + "12.34MB till 17-12-2026, Social Bundle: 56.78MB, YouTube Night: 1234.56MB, "
                    + "YouTube Night Bonus: 78.90MB (Expired). To rollover expired data, dial "
                    + "*312#. 10% CASHBACK.";
    private static final String MTN_BALANCE_2 =
            "Your data balances: Daily: 123.45MB @N0.19/MB expires 12/12/2026 Daily Voice: "
                    + "1.50mins. Bumpa Pulse Month 2 Data: 2GB expires 26/12/2026. "
                    + "MTN X Point balance: 99.";

    // Marketing messages that mention data but are not purchases.
    private static final String AIRTEL_PROMO_1 =
            "You're in for Airtel's Recharge and win Jollof! Send JOLLOF to 278 for a chance to "
                    + "win N10,000 every hour.";
    private static final String MTN_PROMO_2 =
            "Never miss a moment of fun with the MTN X Stream bundle! Enjoy 1GB at N300 by "
                    + "dialing *406*4#, valid for 7 days.";
    private static final String MTN_PROMO_3 =
            "Real talk. Real insights. Dial *306*65# to JOIN.";

    // Other networks, similar shapes.
    private static final String AIRTEL_PURCHASE =
            "You have successfully activated 1.5GB data plan at N800. Valid till 13/12/2026.";
    private static final String GLO_BALANCE =
            "Your data balance is 321.4MB valid until 20/12/2026.";
    private static final String NINE_MOBILE_PURCHASE =
            "You have successfully purchased 1GB data bundle for N450.";
    private static final String NINE_MOBILE_PROMO =
            "Send WIN to 5000 for a chance to win N3000.";

    @Test
    public void mtnPurchasesArePurchases() {
        assertEquals(SmsClassifier.Kind.PURCHASE, SmsClassifier.classify(MTN_PURCHASE_1));
        assertEquals(SmsClassifier.Kind.PURCHASE, SmsClassifier.classify(MTN_PURCHASE_2));
    }

    @Test
    public void mtnBalancesAreBalances() {
        assertEquals(SmsClassifier.Kind.BALANCE, SmsClassifier.classify(MTN_BALANCE_1));
        assertEquals(SmsClassifier.Kind.BALANCE, SmsClassifier.classify(MTN_BALANCE_2));
    }

    @Test
    public void balanceWithPromoTailIsStillBalance() {
        // MTN_BALANCE_1 ends with "dial *312#" and "10% CASHBACK" but is a snapshot, not a purchase.
        assertEquals(SmsClassifier.Kind.BALANCE, SmsClassifier.classify(MTN_BALANCE_1));
        assertNotEquals(SmsClassifier.Kind.PURCHASE, SmsClassifier.classify(MTN_BALANCE_1));
        assertNotEquals(SmsClassifier.Kind.PROMO, SmsClassifier.classify(MTN_BALANCE_1));
    }

    @Test
    public void promosArePromosAndNeverPurchases() {
        assertEquals(SmsClassifier.Kind.PROMO, SmsClassifier.classify(AIRTEL_PROMO_1));
        assertEquals(SmsClassifier.Kind.PROMO, SmsClassifier.classify(MTN_PROMO_2));
        assertEquals(SmsClassifier.Kind.PROMO, SmsClassifier.classify(MTN_PROMO_3));
        assertNotEquals(SmsClassifier.Kind.PURCHASE, SmsClassifier.classify(MTN_PROMO_2));
    }

    @Test
    public void otherCarriersClassify() {
        assertEquals(SmsClassifier.Kind.PURCHASE, SmsClassifier.classify(AIRTEL_PURCHASE));
        assertEquals(SmsClassifier.Kind.BALANCE, SmsClassifier.classify(GLO_BALANCE));
        assertEquals(SmsClassifier.Kind.PURCHASE, SmsClassifier.classify(NINE_MOBILE_PURCHASE));
        assertEquals(SmsClassifier.Kind.PROMO, SmsClassifier.classify(NINE_MOBILE_PROMO));
    }

    @Test
    public void purchaseAmountsParse() {
        assertEquals(1024L, SmsClassifier.parseAmountMB(MTN_PURCHASE_1));
        assertEquals(2048L, SmsClassifier.parseAmountMB(MTN_PURCHASE_2));
        assertEquals(1024L, SmsClassifier.parseAmountMB(MTN_PROMO_2));
    }

    @Test
    public void emptyOrNonDataIsOther() {
        assertEquals(SmsClassifier.Kind.OTHER, SmsClassifier.classify(""));
        assertEquals(SmsClassifier.Kind.OTHER, SmsClassifier.classify(null));
        assertEquals(SmsClassifier.Kind.OTHER, SmsClassifier.classify("Hello, how are you?"));
    }

    @Test
    public void airtelNairaOnlyPurchaseIsPurchase() {
        // Airtel often confirms only the price, not the bundle size.
        String body = "Dear customer, you have bought a data bundle of N1,234. Thank you.";
        assertEquals(SmsClassifier.Kind.PURCHASE, SmsClassifier.classify(body));
        assertEquals(1234L, SmsClassifier.parseNaira(body));
        assertEquals(0L, SmsClassifier.parseAmountMB(body));
    }

    @Test
    public void airtimeRechargeIsNotDataPurchase() {
        String body = "You have successfully recharged N100 airtime. Your balance is N50.";
        assertNotEquals(SmsClassifier.Kind.PURCHASE, SmsClassifier.classify(body));
    }

    @Test
    public void nairaParsing() {
        assertEquals(450L, SmsClassifier.parseNaira(MTN_PURCHASE_1));
        assertEquals(600L, SmsClassifier.parseNaira(MTN_PURCHASE_2));
        assertEquals(1234L, SmsClassifier.parseNaira("Bought for \u20a61,234 today"));
        assertEquals(1300L, SmsClassifier.parseNaira("You bought N1300 bundle"));
    }
}
