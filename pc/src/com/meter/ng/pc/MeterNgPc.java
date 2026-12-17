package com.meter.ng.pc;

import javax.swing.*;
import javax.swing.border.AbstractBorder;
import javax.swing.border.EmptyBorder;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.plaf.basic.BasicScrollBarUI;
import java.awt.*;
import java.awt.datatransfer.StringSelection;
import java.awt.event.MouseAdapter;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.awt.event.MouseEvent;
import java.awt.geom.RoundRectangle2D;
import java.io.BufferedReader;
import java.io.File;
import java.io.InputStreamReader;
import java.net.NetworkInterface;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

/**
 * Meter NG PC Companion (beta).
 * Android-style dashboard: connection detection, interface totals, process list,
 * Windows Firewall blocking, and a plain-English report. No SMS on PC.
 */
public final class MeterNgPc {
    private static final Color BG = new Color(0x08, 0x0B, 0x09);
    private static final Color PANEL = new Color(0x11, 0x17, 0x11);
    private static final Color PANEL_2 = new Color(0x0D, 0x13, 0x0E);
    private static final Color LINE = new Color(0x24, 0x30, 0x26);
    private static final Color INK = new Color(0xF3, 0xF1, 0xE8);
    private static final Color MUTED = new Color(0x8D, 0x97, 0x8F);
    private static final Color MUTED_2 = new Color(0x62, 0x6C, 0x65);
    private static final Color LIME = new Color(0xC6, 0xFF, 0x4A);
    private static final Color AMBER = new Color(0xFF, 0xB8, 0x4D);
    private static final Color SELECTED = new Color(0x2A, 0x3A, 0x22);

    private static final boolean WINDOWS = System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win");
    private static final boolean MAC = System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("mac");
    private static final String VERSION = "0.1.0-pc-beta";

    private JFrame frame;
    private RoundedLabel chip;
    private JLabel connectionValue;
    private JLabel interfaceValue;
    private JLabel totalsValue;
    private JLabel adminValue;
    private JLabel blockedValue;
    private JTextField search;
    private DefaultListModel<Proc> procModel;
    private JList<Proc> procList;
    private JTextArea reportArea;
    private List<Proc> allProcs = new ArrayList<>();

    public static void main(String[] args) {
        for (String arg : args) {
            if ("--cli".equals(arg)) {
                cli();
                return;
            }
        }
        try {
            UIManager.setLookAndFeel(UIManager.getCrossPlatformLookAndFeelClassName());
        } catch (Exception ignored) {
            // Use the default look and feel.
        }
        UIManager.put("Panel.background", BG);
        UIManager.put("OptionPane.background", PANEL);
        UIManager.put("OptionPane.messageForeground", INK);
        UIManager.put("Button.background", PANEL);
        UIManager.put("Button.foreground", INK);
        UIManager.put("Label.foreground", INK);
        UIManager.put("List.background", PANEL);
        UIManager.put("List.foreground", INK);
        UIManager.put("List.selectionBackground", SELECTED);
        UIManager.put("List.selectionForeground", LIME);
        UIManager.put("TextField.background", PANEL_2);
        UIManager.put("TextField.foreground", INK);
        UIManager.put("TextField.caretForeground", LIME);
        UIManager.put("TextArea.background", PANEL_2);
        UIManager.put("TextArea.foreground", INK);
        UIManager.put("ScrollPane.background", PANEL);
        UIManager.put("Viewport.background", PANEL);
        SwingUtilities.invokeLater(() -> new MeterNgPc().build());
    }

    private static void cli() {
        NetInfo net = netInfo();
        System.out.println("Meter NG PC Companion " + VERSION);
        System.out.println("OS: " + System.getProperty("os.name") + " " + System.getProperty("os.version"));
        System.out.println("Connection: " + net.type + " (" + net.name + ")");
        System.out.println("Received since boot: " + (net.rx >= 0 ? net.rx + " bytes" : "unavailable"));
        System.out.println("Sent since boot: " + (net.tx >= 0 ? net.tx + " bytes" : "unavailable"));
        System.out.println("Processes: " + processes().size());
        System.out.println("Blocked rules: " + blockedRules().size());
    }

    private void build() {
        frame = new JFrame("Meter NG PC");
        frame.setDefaultCloseOperation(WindowConstants.EXIT_ON_CLOSE);
        frame.setMinimumSize(new Dimension(880, 640));
        frame.setSize(1020, 800);
        frame.setLocationRelativeTo(null);

        JPanel content = new JPanel(new GridBagLayout());
        content.setBackground(BG);
        content.setBorder(new EmptyBorder(18, 18, 18, 18));
        GridBagConstraints c = new GridBagConstraints();
        c.gridx = 0;
        c.weightx = 1;
        c.fill = GridBagConstraints.HORIZONTAL;
        c.insets = new Insets(0, 0, 14, 0);

        c.gridy = 0;
        content.add(buildHeader(), c);

        c.gridy = 1;
        content.add(buildStatusCard(), c);

        c.gridy = 2;
        content.add(buildControlCard(), c);

        c.gridy = 3;
        content.add(buildReportCard(), c);

        c.gridy = 4;
        content.add(buildContactCard(), c);

        c.gridy = 5;
        c.weighty = 1;
        c.fill = GridBagConstraints.BOTH;
        content.add(Box.createGlue(), c);

        JScrollPane mainScroll = new JScrollPane(content);
        mainScroll.setBorder(null);
        mainScroll.getViewport().setBackground(BG);
        mainScroll.setBackground(BG);
        mainScroll.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
        mainScroll.getVerticalScrollBar().setUnitIncrement(18);
        styleScroll(mainScroll, false);
        mainScroll.getViewport().setBackground(BG);
        mainScroll.setBackground(BG);
        frame.setContentPane(mainScroll);
        frame.setVisible(true);
        refreshAll();

        Timer timer = new Timer(5000, e -> refreshStatusOnly());
        timer.start();
    }

    private JPanel buildHeader() {
        JPanel header = new JPanel(new GridBagLayout());
        header.setOpaque(false);
        GridBagConstraints c = new GridBagConstraints();
        c.gridx = 0;
        c.weightx = 1;
        c.fill = GridBagConstraints.HORIZONTAL;
        c.anchor = GridBagConstraints.WEST;

        JPanel brandRow = new JPanel(new BorderLayout());
        brandRow.setOpaque(false);
        JPanel brand = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        brand.setOpaque(false);
        brand.add(label("METER", LIME, 26, Font.BOLD, false));
        brand.add(label(" NG", MUTED, 14, Font.BOLD, false));
        chip = new RoundedLabel("…", LIME, PANEL, LIME);
        brandRow.add(brand, BorderLayout.WEST);
        brandRow.add(chip, BorderLayout.EAST);
        c.gridy = 0;
        c.insets = new Insets(0, 0, 10, 0);
        header.add(brandRow, c);

        JPanel title = new JPanel();
        title.setOpaque(false);
        title.setLayout(new BoxLayout(title, BoxLayout.Y_AXIS));
        JLabel line1 = label("Your data.", INK, 34, Font.PLAIN, true);
        line1.setHorizontalAlignment(SwingConstants.LEFT);
        JLabel line2 = label("One lane.", INK, 34, Font.PLAIN, true);
        line2.setHorizontalAlignment(SwingConstants.LEFT);
        title.add(line1);
        title.add(line2);
        c.gridy = 1;
        c.insets = new Insets(0, 0, 6, 0);
        header.add(title, c);

        JPanel subtitle = new JPanel(new BorderLayout());
        subtitle.setOpaque(false);
        subtitle.add(label("Scans this device, then blocks data per app.", MUTED, 12, Font.PLAIN, false),
                BorderLayout.WEST);
        subtitle.add(label("built by JustAb", LIME, 10, Font.BOLD, false), BorderLayout.EAST);
        c.gridy = 2;
        c.insets = new Insets(0, 0, 0, 0);
        header.add(subtitle, c);
        return header;
    }

    private JPanel buildStatusCard() {
        JPanel card = card("Current status");
        connectionValue = addRow(card, "Connection", "—");
        interfaceValue = addRow(card, "Interface", "—");
        totalsValue = addRow(card, "Data since boot", "—");
        adminValue = addRow(card, "Admin", "—");
        blockedValue = addRow(card, "Blocked rules", "—");
        return card;
    }

    private JPanel buildControlCard() {
        JPanel card = card("Processes");
        card.add(hint("Select one or more processes. Blocking uses Windows Firewall and needs administrator rights."));
        card.add(Box.createVerticalStrut(8));
        card.add(hint("Search apps"));
        card.add(Box.createVerticalStrut(4));

        search = new RoundedTextField();
        search.setMaximumSize(new Dimension(Integer.MAX_VALUE, 38));
        search.setAlignmentX(Component.LEFT_ALIGNMENT);
        search.setText("Search processes…");
        search.setForeground(MUTED_2);
        search.addFocusListener(new FocusAdapter() {
            @Override
            public void focusGained(FocusEvent e) {
                if ("Search processes…".equals(search.getText())) {
                    search.setText("");
                    search.setForeground(INK);
                }
            }

            @Override
            public void focusLost(FocusEvent e) {
                if (search.getText().isEmpty()) {
                    search.setText("Search processes…");
                    search.setForeground(MUTED_2);
                }
            }
        });
        search.getDocument().addDocumentListener(new DocumentListener() {
            public void insertUpdate(DocumentEvent e) { applyFilter(); }
            public void removeUpdate(DocumentEvent e) { applyFilter(); }
            public void changedUpdate(DocumentEvent e) { applyFilter(); }
        });
        card.add(search);
        card.add(Box.createVerticalStrut(8));

        procModel = new DefaultListModel<>();
        procList = new JList<>(procModel);
        procList.setBackground(PANEL);
        procList.setForeground(INK);
        procList.setSelectionBackground(SELECTED);
        procList.setSelectionForeground(LIME);
        procList.setSelectionMode(ListSelectionModel.MULTIPLE_INTERVAL_SELECTION);
        procList.setCellRenderer(new ProcessRenderer());
        JScrollPane listScroll = new JScrollPane(procList);
        listScroll.setPreferredSize(new Dimension(10, 250));
        listScroll.setMaximumSize(new Dimension(Integer.MAX_VALUE, 250));
        listScroll.setAlignmentX(Component.LEFT_ALIGNMENT);
        styleScroll(listScroll, true);
        card.add(listScroll);
        card.add(Box.createVerticalStrut(8));

        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        buttons.setOpaque(false);
        buttons.setAlignmentX(Component.LEFT_ALIGNMENT);
        JButton refresh = button("Refresh", false);
        JButton block = button("Block selected", true);
        JButton unblock = button("Unblock selected", false);
        refresh.addActionListener(e -> refreshAll());
        block.addActionListener(e -> blockSelected());
        unblock.addActionListener(e -> unblockSelected());
        buttons.add(refresh);
        buttons.add(block);
        buttons.add(unblock);
        card.add(buttons);
        return card;
    }

    private JPanel buildReportCard() {
        JPanel card = card("Plain-English report");
        reportArea = new JTextArea();
        reportArea.setEditable(false);
        reportArea.setBackground(PANEL_2);
        reportArea.setForeground(INK);
        reportArea.setFont(mono(12, Font.PLAIN));
        reportArea.setLineWrap(true);
        reportArea.setWrapStyleWord(true);
        reportArea.setBorder(new EmptyBorder(10, 12, 10, 12));
        JScrollPane reportScroll = new JScrollPane(reportArea);
        reportScroll.setPreferredSize(new Dimension(10, 220));
        reportScroll.setMaximumSize(new Dimension(Integer.MAX_VALUE, 220));
        reportScroll.setAlignmentX(Component.LEFT_ALIGNMENT);
        styleScroll(reportScroll, true);
        card.add(reportScroll);
        return card;
    }

    private JPanel buildContactCard() {
        JPanel card = card("Meet the developer");
        card.add(hint("Questions or setup help? Reach me directly."));
        card.add(Box.createVerticalStrut(8));
        addContactRow(card, BrandIcon.GMAIL, "Email", "miraclemosesabraham1@gmail.com", this::openEmail);
        addContactRow(card, BrandIcon.WHATSAPP, "WhatsApp", "Message me", this::openWhatsApp);
        addContactRow(card, BrandIcon.PHONE, "Call", "0708 552 3261", () -> copyNumber("07085523261"));
        addContactRow(card, BrandIcon.PHONE, "Call", "0704 052 3079", () -> copyNumber("07040523079"));
        JLabel footer = label("Built by JustAb · Meter NG PC Companion · beta", MUTED_2, 10, Font.PLAIN, false);
        footer.setAlignmentX(Component.LEFT_ALIGNMENT);
        card.add(Box.createVerticalStrut(8));
        card.add(footer);
        return card;
    }

    private JPanel card(String title) {
        JPanel card = new JPanel();
        card.setLayout(new BoxLayout(card, BoxLayout.Y_AXIS));
        card.setOpaque(false);
        card.setBorder(new RoundedBorder(14, PANEL, LINE, new Insets(14, 16, 14, 16)));
        JLabel heading = label(title, INK, 20, Font.PLAIN, true);
        heading.setAlignmentX(Component.LEFT_ALIGNMENT);
        card.add(heading);
        card.add(Box.createVerticalStrut(8));
        return card;
    }

    private JLabel addRow(JPanel card, String labelText, String valueText) {
        JPanel row = new JPanel(new BorderLayout());
        row.setOpaque(false);
        row.setMaximumSize(new Dimension(Integer.MAX_VALUE, 22));
        row.setAlignmentX(Component.LEFT_ALIGNMENT);
        row.add(label(labelText, MUTED, 11, Font.PLAIN, false), BorderLayout.WEST);
        JLabel value = label(valueText, INK, 12, Font.BOLD, false);
        value.setHorizontalAlignment(SwingConstants.RIGHT);
        row.add(value, BorderLayout.EAST);
        card.add(row);
        card.add(Box.createVerticalStrut(5));
        return value;
    }

    private JLabel hint(String text) {
        JLabel hint = label(text, MUTED_2, 10, Font.PLAIN, false);
        hint.setAlignmentX(Component.LEFT_ALIGNMENT);
        return hint;
    }

    private void addContactRow(JPanel card, int iconType, String title, String value, Runnable action) {
        JPanel row = new JPanel(new BorderLayout(10, 0));
        row.setOpaque(false);
        row.setMaximumSize(new Dimension(Integer.MAX_VALUE, 42));
        row.setAlignmentX(Component.LEFT_ALIGNMENT);
        row.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        row.add(new JLabel(new BrandIcon(iconType, 28)), BorderLayout.WEST);
        JPanel texts = new JPanel();
        texts.setOpaque(false);
        texts.setLayout(new BoxLayout(texts, BoxLayout.Y_AXIS));
        texts.add(label(title, MUTED_2, 9, Font.BOLD, false));
        texts.add(label(value, INK, 11, Font.PLAIN, false));
        row.add(texts, BorderLayout.CENTER);
        row.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                action.run();
            }
        });
        card.add(row);
        card.add(Box.createVerticalStrut(6));
    }

    private void refreshStatusOnly() {
        NetInfo net = netInfo();
        updateStatus(net);
        if (WINDOWS) blockedValue.setText(String.valueOf(blockedRules().size()));
    }

    private void refreshAll() {
        NetInfo net = netInfo();
        updateStatus(net);
        allProcs = processes();
        applyFilter();
        List<String> rules = blockedRules();
        blockedValue.setText(String.valueOf(rules.size()));
        StringBuilder report = new StringBuilder();
        report.append("Meter NG PC Companion ").append(VERSION).append("\n");
        report.append("OS: ").append(System.getProperty("os.name")).append(" ")
                .append(System.getProperty("os.version")).append("\n");
        report.append("Connection: ").append(net.type).append(" (").append(net.name).append(")\n");
        report.append("Data since boot: ").append(bytes(net.rx)).append(" received, ")
                .append(bytes(net.tx)).append(" sent\n");
        report.append("Processes found: ").append(allProcs.size()).append("\n");
        report.append("Blocked rules: ").append(rules.size()).append("\n");
        if (!rules.isEmpty()) {
            report.append("\n");
            for (String rule : rules) report.append("- ").append(rule).append("\n");
        }
        report.append("\nWhat this beta does\n");
        report.append("- Detects Wi-Fi, Ethernet, or another active connection.\n");
        report.append("- Shows interface data totals since boot.\n");
        report.append("- Lists running processes.\n");
        report.append("- Blocks selected programs with Windows Firewall (admin) on Windows.\n");
        report.append("\nWhat it cannot do yet\n");
        report.append("- Per-app byte counts on Windows need native ETW code. This beta shows interface totals only.\n");
        report.append("- SMS evidence is not available on a PC.\n");
        report.append("- Blocking on macOS and Linux is not implemented in this beta.\n");
        report.append("\nBuilt by JustAb. Do not copy or rebrand this app.\n");
        reportArea.setText(report.toString());
        reportArea.setCaretPosition(0);
    }

    private void applyFilter() {
        if (procModel == null) return;
        String raw = search == null ? "" : search.getText().trim();
        if ("Search processes…".equals(raw)) raw = "";
        String query = raw.toLowerCase(Locale.ROOT);
        procModel.clear();
        for (Proc p : allProcs) {
            if (query.isEmpty()
                    || p.name.toLowerCase(Locale.ROOT).contains(query)
                    || p.path.toLowerCase(Locale.ROOT).contains(query)) {
                procModel.addElement(p);
            }
        }
    }

    private void updateStatus(NetInfo net) {
        chip.setText(net.type.toUpperCase(Locale.ROOT));
        chip.setColors(PANEL, net.type.equals("Network") ? AMBER : LIME);
        connectionValue.setText(net.type);
        interfaceValue.setText(net.name);
        totalsValue.setText(bytes(net.rx) + " received · " + bytes(net.tx) + " sent");
        if (WINDOWS) {
            adminValue.setText(isAdmin() ? "yes · firewall blocking ready" : "no · run as administrator");
        } else {
            adminValue.setText("blocking is Windows-only");
        }
    }

    private void blockSelected() {
        List<Proc> selected = procList.getSelectedValuesList();
        if (selected.isEmpty()) {
            info("Select one or more processes first.");
            return;
        }
        if (!WINDOWS) {
            info("Blocking selected programs is Windows-only in this beta.");
            return;
        }
        if (!isAdmin()) {
            info("Run Meter NG PC as administrator to change Windows Firewall rules.");
            return;
        }
        StringBuilder names = new StringBuilder();
        for (int i = 0; i < selected.size() && i < 6; i++) {
            names.append("\n• ").append(selected.get(i).name);
        }
        int choice = JOptionPane.showConfirmDialog(frame,
                "Block " + selected.size() + " process(es) from outbound network access?" + names
                        + "\n\nBlocking system processes can break Windows. Only block apps you recognise.",
                "Block selected", JOptionPane.OK_CANCEL_OPTION, JOptionPane.WARNING_MESSAGE);
        if (choice != JOptionPane.OK_OPTION) return;
        for (Proc proc : selected) {
            String rule = ruleName(proc);
            run("netsh", "advfirewall", "firewall", "add", "rule",
                    "name=" + rule, "dir=out", "program=" + proc.path, "action=block", "enable=yes");
        }
        refreshAll();
        info("Block request sent for " + selected.size() + " process(es).");
    }

    private void unblockSelected() {
        List<Proc> selected = procList.getSelectedValuesList();
        if (selected.isEmpty()) {
            info("Select one or more processes first.");
            return;
        }
        if (!WINDOWS) {
            info("Blocking selected programs is Windows-only in this beta.");
            return;
        }
        if (!isAdmin()) {
            info("Run Meter NG PC as administrator to change Windows Firewall rules.");
            return;
        }
        for (Proc proc : selected) {
            run("netsh", "advfirewall", "firewall", "delete", "rule", "name=" + ruleName(proc));
        }
        refreshAll();
        info("Unblock request sent for " + selected.size() + " process(es).");
    }

    private static String ruleName(Proc proc) {
        return "Meter NG block " + Integer.toHexString(proc.path.hashCode());
    }

    private static List<String> blockedRules() {
        List<String> rules = new ArrayList<>();
        if (!WINDOWS) return rules;
        String output = run("netsh", "advfirewall", "firewall", "show", "rule", "name=all");
        for (String line : output.split("\\R")) {
            String trimmed = line.trim();
            int index = trimmed.indexOf("Meter NG block ");
            if (index >= 0) rules.add(trimmed.substring(index).trim());
        }
        return rules;
    }

    private static boolean isAdmin() {
        if (!WINDOWS) return false;
        try {
            Process process = new ProcessBuilder("net", "session").redirectErrorStream(true).start();
            return process.waitFor(5, TimeUnit.SECONDS) && process.exitValue() == 0;
        } catch (Exception error) {
            return false;
        }
    }

    private static List<Proc> processes() {
        List<Proc> list = new ArrayList<>();
        try {
            ProcessHandle.allProcesses().forEach(handle -> {
                try {
                    if (handle.info().command().isPresent()) {
                        String path = handle.info().command().get();
                        String name = new File(path).getName();
                        if (!name.isEmpty()) list.add(new Proc(handle.pid(), name, path));
                    }
                } catch (Exception ignored) {
                    // Skip processes we cannot inspect.
                }
            });
        } catch (Exception ignored) {
            // Return what we have.
        }
        list.sort(Comparator.comparing(p -> p.name.toLowerCase(Locale.ROOT)));
        return list.stream().limit(800).collect(Collectors.toList());
    }

    private static NetInfo netInfo() {
        String type = "Network";
        String name = "—";
        try {
            List<NetworkInterface> up = new ArrayList<>();
            for (NetworkInterface ni : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (ni.isUp() && !ni.isLoopback()) up.add(ni);
            }
            NetworkInterface chosen = null;
            for (NetworkInterface ni : up) {
                String text = (ni.getDisplayName() + " " + ni.getName()).toLowerCase(Locale.ROOT);
                if (text.contains("wi-fi") || text.contains("wifi") || text.contains("wireless")
                        || text.contains("wlan") || text.contains("wlp")) {
                    chosen = ni;
                    type = "Wi-Fi";
                    break;
                }
            }
            if (chosen == null) {
                for (NetworkInterface ni : up) {
                    String text = (ni.getDisplayName() + " " + ni.getName()).toLowerCase(Locale.ROOT);
                    if (text.contains("ethernet") || text.startsWith("eth")
                            || text.contains("enp") || text.contains("eno")) {
                        chosen = ni;
                        type = "Ethernet";
                        break;
                    }
                }
            }
            if (chosen == null && !up.isEmpty()) {
                chosen = up.get(0);
                type = "Network";
            }
            if (chosen != null) name = chosen.getDisplayName();
        } catch (Exception ignored) {
            // Keep the defaults.
        }
        long[] totals = totals();
        return new NetInfo(type, name, totals[0], totals[1]);
    }

    private static long[] totals() {
        if (WINDOWS) {
            String output = run("netstat", "-e");
            for (String line : output.split("\\R")) {
                String trimmed = line.trim();
                if (trimmed.startsWith("Bytes")) {
                    String[] parts = trimmed.split("\\s+");
                    if (parts.length >= 3) {
                        try {
                            return new long[]{Long.parseLong(parts[1]), Long.parseLong(parts[2])};
                        } catch (NumberFormatException ignored) {
                            return new long[]{-1, -1};
                        }
                    }
                }
            }
            return new long[]{-1, -1};
        }
        if (MAC) {
            long rx = 0, tx = 0;
            String output = run("netstat", "-ib");
            for (String line : output.split("\\R")) {
                String[] parts = line.trim().split("\\s+");
                if (parts.length >= 10 && !parts[0].equals("Name") && !parts[0].startsWith("lo")) {
                    try {
                        rx += Long.parseLong(parts[6]);
                        tx += Long.parseLong(parts[9]);
                    } catch (NumberFormatException ignored) {
                        // Skip rows that do not have byte columns.
                    }
                }
            }
            return rx > 0 || tx > 0 ? new long[]{rx, tx} : new long[]{-1, -1};
        }
        long rx = 0, tx = 0;
        try {
            for (String line : Files.readAllLines(Paths.get("/proc/net/dev"))) {
                int colon = line.indexOf(':');
                if (colon < 0) continue;
                String iface = line.substring(0, colon).trim();
                if (iface.equals("lo")) continue;
                String[] parts = line.substring(colon + 1).trim().split("\\s+");
                if (parts.length >= 9) {
                    try {
                        rx += Long.parseLong(parts[0]);
                        tx += Long.parseLong(parts[8]);
                    } catch (NumberFormatException ignored) {
                        // Skip malformed lines.
                    }
                }
            }
        } catch (Exception ignored) {
            return new long[]{-1, -1};
        }
        return rx > 0 || tx > 0 ? new long[]{rx, tx} : new long[]{-1, -1};
    }

    private static String run(String... command) {
        try {
            ProcessBuilder builder = new ProcessBuilder(command);
            builder.redirectErrorStream(true);
            Process process = builder.start();
            StringBuilder output = new StringBuilder();
            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) output.append(line).append('\n');
            }
            process.waitFor(10, TimeUnit.SECONDS);
            return output.toString();
        } catch (Exception error) {
            return "";
        }
    }

    private static String bytes(long value) {
        if (value < 0) return "—";
        if (value < 1024) return value + " B";
        double kb = value / 1024.0;
        if (kb < 1024) return String.format(Locale.UK, "%.1f KB", kb);
        double mb = kb / 1024.0;
        if (mb < 1024) return String.format(Locale.UK, "%.1f MB", mb);
        return String.format(Locale.UK, "%.2f GB", mb / 1024.0);
    }

    private void openEmail() {
        try {
            if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.MAIL)) {
                Desktop.getDesktop().mail(new URI("mailto:miraclemosesabraham1@gmail.com"));
                return;
            }
        } catch (Exception ignored) {
            // Fall through to the browser.
        }
        openUri("mailto:miraclemosesabraham1@gmail.com");
    }

    private void openWhatsApp() {
        openUri("https://wa.me/2349018484149?text=Hello%2C%20i%20got%20your%20contact%20from%20meter%20ng");
    }

    private void openUri(String uri) {
        try {
            if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
                Desktop.getDesktop().browse(new URI(uri));
                return;
            }
        } catch (Exception ignored) {
            // Fall through to a message.
        }
        info(uri);
    }

    private void copyNumber(String number) {
        Toolkit.getDefaultToolkit().getSystemClipboard()
                .setContents(new StringSelection(number), null);
        info("Number copied: " + number);
    }

    private void info(String message) {
        JOptionPane.showMessageDialog(frame, message, "Meter NG PC", JOptionPane.INFORMATION_MESSAGE);
    }

    private JLabel label(String text, Color color, int size, int style, boolean serif) {
        JLabel label = new JLabel(text);
        label.setForeground(color);
        label.setFont(serif ? serif(size, style) : sans(size, style));
        return label;
    }

    private static Font serif(int size, int style) {
        return new Font("Serif", style, size);
    }

    private static Font sans(int size, int style) {
        return new Font("Segoe UI", style, size);
    }

    private static Font mono(int size, int style) {
        return new Font("Consolas", style, size);
    }

    private JButton button(String text, boolean primary) {
        return new RoundedButton(text, primary ? LIME : PANEL, primary ? LIME : LINE,
                primary ? BG : INK);
    }

    private static void styleScroll(JScrollPane scroll, boolean border) {
        scroll.setBorder(border ? new RoundedBorder(10, PANEL_2, LINE, new Insets(1, 1, 1, 1)) : null);
        scroll.getViewport().setBackground(PANEL);
        scroll.setBackground(PANEL);
        scroll.getVerticalScrollBar().setPreferredSize(new Dimension(10, 0));
        scroll.getVerticalScrollBar().setUI(new BasicScrollBarUI() {
            @Override
            protected void configureScrollBarColors() {
                thumbColor = new Color(0x3A, 0x4A, 0x3A);
                trackColor = PANEL;
            }

            @Override
            protected JButton createDecreaseButton(int orientation) {
                return zeroButton();
            }

            @Override
            protected JButton createIncreaseButton(int orientation) {
                return zeroButton();
            }

            private JButton zeroButton() {
                JButton button = new JButton();
                button.setPreferredSize(new Dimension(0, 0));
                button.setMinimumSize(new Dimension(0, 0));
                button.setMaximumSize(new Dimension(0, 0));
                return button;
            }

            @Override
            protected void paintThumb(Graphics g, JComponent c, Rectangle r) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setColor(new Color(0x3A, 0x4A, 0x3A));
                g2.fillRoundRect(r.x + 2, r.y + 2, r.width - 4, r.height - 4, 8, 8);
                g2.dispose();
            }

            @Override
            protected void paintTrack(Graphics g, JComponent c, Rectangle r) {
                g.setColor(PANEL);
                g.fillRect(r.x, r.y, r.width, r.height);
            }
        });
    }

    private static final class ProcessRenderer implements ListCellRenderer<Proc> {
        @Override
        public Component getListCellRendererComponent(JList<? extends Proc> list, Proc proc, int index,
                                                      boolean selected, boolean focus) {
            JPanel row = new JPanel(new BorderLayout(8, 0));
            row.setBackground(selected ? SELECTED : PANEL);
            row.setBorder(new EmptyBorder(6, 8, 6, 8));
            JPanel texts = new JPanel();
            texts.setOpaque(false);
            texts.setLayout(new BoxLayout(texts, BoxLayout.Y_AXIS));
            JLabel name = new JLabel(proc.name);
            name.setForeground(selected ? LIME : INK);
            name.setFont(sans(12, Font.BOLD));
            JLabel path = new JLabel(proc.path);
            path.setForeground(MUTED);
            path.setFont(mono(9, Font.PLAIN));
            texts.add(name);
            texts.add(path);
            row.add(texts, BorderLayout.CENTER);
            JLabel pid = new JLabel("PID " + proc.pid);
            pid.setForeground(MUTED_2);
            pid.setFont(mono(9, Font.PLAIN));
            row.add(pid, BorderLayout.EAST);
            return row;
        }
    }

    private static final class RoundedTextField extends JTextField {
        RoundedTextField() {
            setOpaque(false);
            setBorder(new EmptyBorder(8, 10, 8, 10));
            setFont(sans(12, Font.PLAIN));
            setForeground(INK);
            setCaretColor(LIME);
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setColor(PANEL_2);
            g2.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 10, 10);
            g2.setColor(LINE);
            g2.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 10, 10);
            g2.dispose();
            super.paintComponent(g);
        }
    }

    private static final class RoundedButton extends JButton {
        private final Color fill;
        private final Color stroke;

        RoundedButton(String text, Color fill, Color stroke, Color foreground) {
            super(text);
            this.fill = fill;
            this.stroke = stroke;
            setOpaque(false);
            setContentAreaFilled(false);
            setFocusPainted(false);
            setForeground(foreground);
            setFont(mono(12, Font.BOLD));
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            setBorder(new EmptyBorder(8, 14, 8, 14));
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setColor(fill);
            g2.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 10, 10);
            g2.setColor(stroke);
            g2.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 10, 10);
            g2.dispose();
            super.paintComponent(g);
        }
    }

    private static final class RoundedLabel extends JLabel {
        private Color fill;
        private Color stroke;

        RoundedLabel(String text, Color foreground, Color fill, Color stroke) {
            super(text, SwingConstants.CENTER);
            this.fill = fill;
            this.stroke = stroke;
            setOpaque(false);
            setForeground(foreground);
            setFont(mono(11, Font.BOLD));
            setBorder(new EmptyBorder(6, 12, 6, 12));
        }

        void setColors(Color fill, Color stroke) {
            this.fill = fill;
            this.stroke = stroke;
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setColor(fill);
            g2.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 10, 10);
            g2.setColor(stroke);
            g2.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 10, 10);
            g2.dispose();
            super.paintComponent(g);
        }
    }

    private static final class RoundedBorder extends AbstractBorder {
        private final int radius;
        private final Color fill;
        private final Color stroke;
        private final Insets insets;

        RoundedBorder(int radius, Color fill, Color stroke, Insets insets) {
            this.radius = radius;
            this.fill = fill;
            this.stroke = stroke;
            this.insets = insets;
        }

        @Override
        public void paintBorder(Component c, Graphics g, int x, int y, int width, int height) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            RoundRectangle2D shape = new RoundRectangle2D.Float(x, y, width - 1, height - 1, radius, radius);
            g2.setColor(fill);
            g2.fill(shape);
            if (stroke != null) {
                g2.setColor(stroke);
                g2.setStroke(new BasicStroke(1f));
                g2.draw(shape);
            }
            g2.dispose();
        }

        @Override
        public Insets getBorderInsets(Component c) {
            return insets;
        }

        @Override
        public Insets getBorderInsets(Component c, Insets target) {
            target.set(insets.top, insets.left, insets.bottom, insets.right);
            return target;
        }
    }

    private static final class BrandIcon implements Icon {
        static final int GMAIL = 0;
        static final int WHATSAPP = 1;
        static final int PHONE = 2;
        private final int type;
        private final int size;

        BrandIcon(int type, int size) {
            this.type = type;
            this.size = size;
        }

        @Override
        public void paintIcon(Component c, Graphics g, int x, int y) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            int s = size;
            if (type == GMAIL) {
                g2.setColor(new Color(0xEA, 0x43, 0x35));
                g2.fillOval(x, y, s, s);
                g2.setColor(Color.WHITE);
                int m = s / 4;
                g2.fillRoundRect(x + m, y + m, s - 2 * m, s - 2 * m, 3, 3);
                g2.setColor(new Color(0xEA, 0x43, 0x35));
                g2.setStroke(new BasicStroke(Math.max(1f, s / 12f)));
                g2.drawLine(x + m, y + m, x + s / 2, y + s / 2);
                g2.drawLine(x + s - m, y + m, x + s / 2, y + s / 2);
            } else if (type == WHATSAPP) {
                g2.setColor(new Color(0x25, 0xD3, 0x66));
                g2.fillOval(x, y, s, s);
                g2.setColor(Color.WHITE);
                g2.setStroke(new BasicStroke(Math.max(2f, s / 9f),
                        BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                g2.drawArc(x + s / 5, y + s / 5, s * 3 / 5, s * 3 / 5, 45, 200);
                g2.drawLine(x + s / 3, y + 2 * s / 3, x + s / 2, y + s / 2);
            } else {
                g2.setColor(LIME);
                g2.fillOval(x, y, s, s);
                g2.setColor(BG);
                g2.setStroke(new BasicStroke(Math.max(2f, s / 9f),
                        BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                g2.drawArc(x + s / 5, y + s / 5, s * 3 / 5, s * 3 / 5, 45, 200);
                g2.drawLine(x + s / 3, y + 2 * s / 3, x + s / 2, y + s / 2);
            }
            g2.dispose();
        }

        @Override
        public int getIconWidth() {
            return size;
        }

        @Override
        public int getIconHeight() {
            return size;
        }
    }

    private static final class NetInfo {
        final String type;
        final String name;
        final long rx;
        final long tx;

        NetInfo(String type, String name, long rx, long tx) {
            this.type = type;
            this.name = name;
            this.rx = rx;
            this.tx = tx;
        }
    }

    private static final class Proc {
        final long pid;
        final String name;
        final String path;

        Proc(long pid, String name, String path) {
            this.pid = pid;
            this.name = name;
            this.path = path;
        }
    }
}
