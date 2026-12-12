package com.meter.ng;

import java.util.ArrayList;
import java.util.List;

public final class AssistantContext {
    public String lastCarrier;
    public String lastApp;
    public String lastTopic;
    public long lastBundleMB;
    public boolean lastBundleSocial;
    public boolean hasReport;
    public final List<String> appNames = new ArrayList<>();
}
