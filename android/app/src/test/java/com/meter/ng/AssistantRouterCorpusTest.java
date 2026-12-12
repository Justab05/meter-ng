package com.meter.ng;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.Calendar;
import java.util.HashSet;
import java.util.Set;
import java.util.TimeZone;

import org.junit.Test;

public class AssistantRouterCorpusTest {
    private static long utc(int year, int month, int day, int hour, int minute) {
        Calendar calendar = Calendar.getInstance(TimeZone.getTimeZone("UTC"));
        calendar.clear();
        calendar.set(year, month - 1, day, hour, minute, 0);
        return calendar.getTimeInMillis();
    }

    private static AssistantContext context() {
        return new AssistantContext();
    }

    @Test
    public void exampleQueryRoutesToInvestigation() {
        long now = utc(2026, 12, 12, 6, 35);
        String query = "on 10th i did 4gb you can see the purchase sms saying i bought 1234 bundle "
                + "check to confirm by the next day morning it was 1.5gb and i could swear i did not "
                + "use much data and just by opening a chat app and a web page the 1.5gb data "
                + "got exhausted in less than 20 minutes help me track this data purchase timelines, "
                + "tell me if it adds up and give me a report on what consumed my airtel data bundle "
                + "from the day of purchase entering the next day";
        AssistantRouter.Route route = AssistantRouter.route(query, context(), now);
        assertEquals(AssistantIntent.INVESTIGATE_PURCHASE, route.intent);
        assertEquals("Airtel", route.carrier);
        assertEquals(1234L, route.amountNaira);
        assertEquals(4096L, route.amountMB);
        assertTrue(route.nextMorning);
        assertEquals(UsageWindow.atStartOfDay(2026, 12, 10), route.targetDayStartMillis);
    }

    @Test
    public void existingIntentsStillRoute() {
        long now = utc(2026, 12, 12, 6, 35);
        assertEquals(AssistantIntent.BUNDLE_FINISHED, AssistantRouter.route(
                "I bought 8GB and 1GB social but it finished in less than 24 hours.", context(), now).intent);
        assertEquals(AssistantIntent.TRACKER_DIRECTIONS, AssistantRouter.route(
                "How do I use the data tracker?", context(), now).intent);
        assertEquals(AssistantIntent.CARRIER_CONTACT, AssistantRouter.route(
                "How can I contact them?", context(), now).intent);
        assertEquals(AssistantIntent.CUSTOM_RANGE_HELP, AssistantRouter.route(
                "How do I get a report for a custom date range?", context(), now).intent);
        assertEquals(AssistantIntent.HELP, AssistantRouter.route(
                "What can you do?", context(), now).intent);
        assertEquals(AssistantIntent.UNKNOWN, AssistantRouter.route(
                "Tell me a joke.", context(), now).intent);
    }

    @Test
    public void dateFormsResolve() {
        long now = utc(2026, 12, 12, 6, 35);
        assertEquals(UsageWindow.atStartOfDay(2026, 12, 10), AssistantRouter.route(
                "on the 10th i bought 1234 bundle, track it", context(), now).targetDayStartMillis);
        assertEquals(UsageWindow.atStartOfDay(2026, 12, 3), AssistantRouter.route(
                "on 3/12 i bought a 1gb plan, track and confirm", context(), now).targetDayStartMillis);
        assertEquals(UsageWindow.atStartOfDay(2026, 12, 1), AssistantRouter.route(
                "on 1 Dec i bought a 2gb plan, check to confirm", context(), now).targetDayStartMillis);
        assertEquals(UsageWindow.atStartOfDay(2026, 12, 11), AssistantRouter.route(
                "yesterday i bought a 1gb plan, track it", context(), now).targetDayStartMillis);
    }

    @Test
    public void fiftyThousandPurchaseQueriesRoute() {
        long now = utc(2026, 12, 12, 6, 35);
        String[] carriers = {"airtel ", "mtn ", "glo ", "9mobile ", ""};
        String[] days = {"on the 10th", "on 10/12", "yesterday", "on the 3rd",
                "on 1 Dec", "today", "on 10-12"};
        String[] amounts = {"1234", "\u20a61,234", "N1300", "800", "300"};
        String[] data = {"4gb", "1.5gb", "1gb", "250mb", ""};
        String[] leads = {"i did %s", "i bought a %s plan", "i purchased a %s bundle",
                "my %s data bundle", "i bought %s"};
        String[] asks = {"help me track this data purchase timelines",
                "tell me if it adds up",
                "give me a report on what consumed my data",
                "check to confirm what ate my bundle",
                "explain what consumed my data and give me a report",
                "track this purchase from the day of purchase to the next day"};
        String[] openers = {"", "please ", "can you "};
        String[] closers = {"", " thanks"};

        final int target = 50_000;
        Set<String> seen = new HashSet<>();
        int routed = 0;
        outer:
        for (String opener : openers) {
            for (String carrier : carriers) {
                for (String day : days) {
                    for (int leadIndex = 0; leadIndex < leads.length; leadIndex++) {
                        for (String amount : amounts) {
                            for (String size : data) {
                                for (String ask : asks) {
                                    for (String closer : closers) {
                                        String token = (leadIndex % 2 == 0) ? size : amount;
                                        String query = opener + carrier + day + " "
                                                + leads[leadIndex].replace("%s", token)
                                                + " for " + amount + " " + ask + closer;
                                        if (!seen.add(query)) continue;
                                        AssistantRouter.Route route = AssistantRouter.route(
                                                query, context(), now);
                                        assertEquals("intent for: " + query,
                                                AssistantIntent.INVESTIGATE_PURCHASE, route.intent);
                                        assertTrue("target day for: " + query,
                                                route.targetDayStartMillis > 0);
                                        assertTrue("price for: " + query,
                                                route.amountNaira > 0);
                                        routed++;
                                        if (routed >= target) break outer;
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        assertEquals(target, routed);
        assertEquals(target, seen.size());
    }

    @Test
    public void customRangePhrasesRoute() {
        long now = utc(2026, 12, 12, 6, 35);
        assertEquals(AssistantIntent.CUSTOM_RANGE_HELP, AssistantRouter.route(
                "I want to pick a custom date range", context(), now).intent);
        assertEquals(AssistantIntent.CUSTOM_RANGE_HELP, AssistantRouter.route(
                "let me choose dates for the report", context(), now).intent);
        assertEquals(AssistantIntent.CUSTOM_RANGE_HELP, AssistantRouter.route(
                "can I select a string of dates", context(), now).intent);
    }
}
