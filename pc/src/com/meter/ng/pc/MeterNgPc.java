package com.meter.ng.pc;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.border.LineBorder;
import java.awt.*;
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
 * Connection detection, interface totals, process list, and Windows Firewall blocking.
 * Per-app byte counts on Windows need native ETW code, so this beta does not claim them.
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

    private static final boolean WINDOWS = System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win");
    private static final boolean MAC = System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("mac");
    private static final String VERSION = "0.1.0-pc-beta";

    private JFrame frame;
    private JLabel chip;
    private JLabel connectionLabel;
    private JLabel interfaceLabel;
    private JLabel totalsLabel;
    private JLabel adminLabel;
    private JLabel blockedLabel;
    private JLabel statusLabel;
    private DefaultListModel<Proc> procModel;
    private JList<Proc> procList;
    private JTextArea reportArea;

    public static void main(String[] args) {
        for (String arg : args) {
            if ("--cli".equals(arg)) {
                cli();
                return;
            }
        }
        try {
            UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
        } catch (Exception ignored) {
            // Use the default look and feel.
        }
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
        frame = new JFrame("Meter NG PC · " + VERSION);
        frame.setDefaultCloseOperation(WindowConstants.EXIT_ON_CLOSE);
        frame.setMinimumSize(new Dimension(900, 620));
        frame.setSize(1040, 720);
        frame.setLocationRelativeTo(null);

        JPanel root = new JPanel(new BorderLayout(0, 12));
        root.setBackground(BG);
        root.setBorder(new EmptyBorder(16, 16, 16, 16));

        JPanel header = new JPanel(new BorderLayout());
        header.setOpaque(false);
        JPanel brandRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        brandRow.setOpaque(false);
        brandRow.add(label("METER", LIME, 24, Font.BOLD));
        brandRow.add(label(" PC", MUTED, 13, Font.BOLD));
        chip = label("…", LIME, 11, Font.BOLD);
        chip.setOpaque(true);
        chip.setBackground(PANEL);
        chip.setBorder(new LineBorder(LIME, 1, true));
        chip.setHorizontalAlignment(SwingConstants.CENTER);
        chip.setPreferredSize(new Dimension(120, 28));
        header.add(brandRow, BorderLayout.WEST);
        header.add(chip, BorderLayout.EAST);

        JPanel status = new JPanel(new GridLayout(0, 1, 3, 3));
        status.setBackground(PANEL);
        status.setBorder(BorderFactory.createCompoundBorder(
                new LineBorder(LINE, 1, true), new EmptyBorder(10, 12, 10, 12)));
        connectionLabel = label("Connection: —", INK, 13, Font.BOLD);
        interfaceLabel = label("Interface: —", MUTED, 12, Font.PLAIN);
        totalsLabel = label("Data since boot: —", MUTED, 12, Font.PLAIN);
        adminLabel = label("Admin: —", MUTED, 12, Font.PLAIN);
        blockedLabel = label("Blocked rules: —", MUTED, 12, Font.PLAIN);
        status.add(connectionLabel);
        status.add(interfaceLabel);
        status.add(totalsLabel);
        status.add(adminLabel);
        status.add(blockedLabel);

        JPanel actions = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        actions.setOpaque(false);
        JButton refresh = button("Refresh");
        JButton block = button("Block selected");
        JButton unblock = button("Unblock selected");
        JButton email = button("Email");
        JButton whatsapp = button("WhatsApp");
        refresh.addActionListener(e -> refreshAll());
        block.addActionListener(e -> blockSelected());
        unblock.addActionListener(e -> unblockSelected());
        email.addActionListener(e -> openEmail());
        whatsapp.addActionListener(e -> openWhatsApp());
        actions.add(refresh);
        actions.add(block);
        actions.add(unblock);
        actions.add(email);
        actions.add(whatsapp);

        JPanel north = new JPanel(new BorderLayout(0, 10));
        north.setOpaque(false);
        north.add(header, BorderLayout.NORTH);
        north.add(status, BorderLayout.CENTER);
        north.add(actions, BorderLayout.SOUTH);

        procModel = new DefaultListModel<>();
        procList = new JList<>(procModel);
        procList.setBackground(PANEL);
        procList.setForeground(INK);
        procList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        procList.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
        procList.setCellRenderer(new DefaultListCellRenderer() {
            @Override
            public Component getListCellRendererComponent(JList<?> list, Object value, int index,
                                                          boolean selected, boolean focus) {
                JLabel label = (JLabel) super.getListCellRendererComponent(list, value, index, selected, focus);
                if (value instanceof Proc) {
                    Proc p = (Proc) value;
                    label.setText(p.name + "   ·   PID " + p.pid);
                    label.setToolTipText(p.path);
                }
                label.setBorder(new EmptyBorder(4, 8, 4, 8));
                return label;
            }
        });
        JScrollPane listScroll = new JScrollPane(procList);
        listScroll.setBorder(new LineBorder(LINE, 1, true));
        JPanel leftPanel = new JPanel(new BorderLayout(0, 6));
        leftPanel.setOpaque(false);
        leftPanel.add(label("Processes", MUTED, 11, Font.BOLD), BorderLayout.NORTH);
        leftPanel.add(listScroll, BorderLayout.CENTER);

        reportArea = new JTextArea();
        reportArea.setEditable(false);
        reportArea.setBackground(PANEL_2);
        reportArea.setForeground(INK);
        reportArea.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
        reportArea.setLineWrap(true);
        reportArea.setWrapStyleWord(true);
        reportArea.setBorder(new EmptyBorder(10, 12, 10, 12));
        JScrollPane reportScroll = new JScrollPane(reportArea);
        reportScroll.setBorder(new LineBorder(LINE, 1, true));
        JPanel rightPanel = new JPanel(new BorderLayout(0, 6));
        rightPanel.setOpaque(false);
        rightPanel.add(label("Report", MUTED, 11, Font.BOLD), BorderLayout.NORTH);
        rightPanel.add(reportScroll, BorderLayout.CENTER);

        JSplitPane split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, leftPanel, rightPanel);
        split.setBorder(null);
        split.setDividerSize(8);
        split.setDividerLocation(360);

        statusLabel = label("Ready.", MUTED_2, 11, Font.PLAIN);
        JLabel footer = label("Built by JustAb · Meter NG PC Companion · beta", MUTED_2, 10, Font.PLAIN);
        JPanel south = new JPanel(new BorderLayout());
        south.setOpaque(false);
        south.add(statusLabel, BorderLayout.WEST);
        south.add(footer, BorderLayout.EAST);

        root.add(north, BorderLayout.NORTH);
        root.add(split, BorderLayout.CENTER);
        root.add(south, BorderLayout.SOUTH);
        frame.setContentPane(root);
        frame.setVisible(true);
        refreshAll();

        Timer timer = new Timer(5000, e -> refreshStatusOnly());
        timer.start();
    }

    private void refreshStatusOnly() {
        NetInfo net = netInfo();
        updateStatus(net);
        if (WINDOWS) {
            blockedLabel.setText("Blocked rules: " + blockedRules().size());
        }
    }

    private void refreshAll() {
        NetInfo net = netInfo();
        updateStatus(net);
        List<Proc> procs = processes();
        procModel.clear();
        for (Proc p : procs) procModel.addElement(p);
        List<String> rules = blockedRules();
        blockedLabel.setText("Blocked rules: " + rules.size());
        StringBuilder report = new StringBuilder();
        report.append("Meter NG PC Companion ").append(VERSION).append("\n");
        report.append("OS: ").append(System.getProperty("os.name")).append(" ")
                .append(System.getProperty("os.version")).append("\n");
        report.append("Connection: ").append(net.type).append(" (").append(net.name).append(")\n");
        report.append("Data since boot: ").append(bytes(net.rx)).append(" received, ")
                .append(bytes(net.tx)).append(" sent\n");
        report.append("Processes found: ").append(procs.size()).append("\n");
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
        statusLabel.setText("Updated " + new java.text.SimpleDateFormat("h:mm:ss a", Locale.UK)
                .format(new java.util.Date()));
    }

    private void updateStatus(NetInfo net) {
        chip.setText(net.type.toUpperCase(Locale.ROOT));
        connectionLabel.setText("Connection: " + net.type);
        interfaceLabel.setText("Interface: " + net.name);
        totalsLabel.setText("Data since boot: " + bytes(net.rx) + " received · " + bytes(net.tx) + " sent");
        if (WINDOWS) {
            adminLabel.setText("Admin: " + (isAdmin()
                    ? "yes (firewall blocking available)"
                    : "no (run as administrator to block)"));
        } else {
            adminLabel.setText("Admin: blocking is Windows-only in this beta");
        }
    }

    private void blockSelected() {
        Proc proc = procList.getSelectedValue();
        if (proc == null) {
            info("Select a process first.");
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
        int choice = JOptionPane.showConfirmDialog(frame,
                "Block " + proc.name + " (PID " + proc.pid + ") from outbound network access?\n\n"
                        + "Blocking system processes can break Windows. Only block apps you recognise.",
                "Block " + proc.name, JOptionPane.OK_CANCEL_OPTION, JOptionPane.WARNING_MESSAGE);
        if (choice != JOptionPane.OK_OPTION) return;
        String rule = ruleName(proc);
        String output = run("netsh", "advfirewall", "firewall", "add", "rule",
                "name=" + rule, "dir=out", "program=" + proc.path, "action=block", "enable=yes");
        refreshAll();
        info("Block request sent.\n\n" + trim(output));
    }

    private void unblockSelected() {
        Proc proc = procList.getSelectedValue();
        if (proc == null) {
            info("Select a process first.");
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
        String rule = ruleName(proc);
        String output = run("netsh", "advfirewall", "firewall", "delete", "rule", "name=" + rule);
        refreshAll();
        info("Unblock request sent.\n\n" + trim(output));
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
            if (trimmed.toLowerCase(Locale.ROOT).startsWith("rule name:")) {
                String name = trimmed.substring("rule name:".length()).trim();
                if (name.startsWith("Meter NG block ")) rules.add(name);
            }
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

    private static String trim(String value) {
        if (value == null) return "";
        String text = value.trim();
        return text.length() > 600 ? text.substring(0, 600) + "…" : text;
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

    private void info(String message) {
        JOptionPane.showMessageDialog(frame, message, "Meter NG PC", JOptionPane.INFORMATION_MESSAGE);
    }

    private JLabel label(String text, Color color, int size, int style) {
        JLabel label = new JLabel(text);
        label.setForeground(color);
        label.setFont(new Font(Font.SANS_SERIF, style, size));
        return label;
    }

    private JButton button(String text) {
        JButton button = new JButton(text);
        button.setFocusPainted(false);
        button.setBackground(PANEL);
        button.setForeground(INK);
        button.setFont(new Font(Font.MONOSPACED, Font.BOLD, 12));
        button.setBorder(BorderFactory.createCompoundBorder(
                new LineBorder(LINE, 1, true), new EmptyBorder(6, 10, 6, 10)));
        return button;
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
