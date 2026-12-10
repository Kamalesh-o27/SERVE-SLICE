import com.fazecast.jSerialComm.SerialPort;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import java.awt.Toolkit;
import java.io.BufferedWriter;
import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.SourceDataLine;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JDialog;
import javax.swing.JFileChooser;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;
import javax.swing.Timer;
import javax.swing.UIManager;
import javax.swing.border.EmptyBorder;
import javax.swing.filechooser.FileNameExtensionFilter;
import javax.swing.table.DefaultTableModel;

public class KitchenDashboard extends JFrame {
    private static final String DEFAULT_PORT = "COM3";

    private static final long LCD_FOCUS_HOLD_MS = 8000L;

    private SerialPort esp32;
    private volatile String selectedPortName = DEFAULT_PORT;
    private String lastSentLcdCommand = "";
    private final ExecutorService serialExecutor = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "esp32-serial-worker");
        t.setDaemon(true);
        return t;
    });

    private final JPanel orderList = new JPanel();
    private final JLabel pendingValue = metricValue("0");
    private final JLabel inProgressValue = metricValue("0");
    private final JLabel completedValue = metricValue("0");
    private final JLabel declinedValue = metricValue("0");

    private final JLabel dbStatusLabel = new JLabel("● DB: Checking");
    private final JLabel espStatusLabel = new JLabel("● ESP32: Checking");

    private final JComboBox<String> portCombo = new JComboBox<>();
    private final JButton refreshPortsButton = new JButton("Refresh Ports");
    private final JButton reconnectButton = new JButton("Reconnect");
    private final JButton soundToggleButton = new JButton("Sound: ON");
    private final JButton salesButton = new JButton("Sales & CSV");

    private final JButton filterPendingBtn = new JButton("Pending (0)");
    private final JButton filterProgressBtn = new JButton("In Progress (0)");
    private final JButton filterDoneBtn = new JButton("Completed / Declined (0)");
    private final JButton filterAllBtn = new JButton("All (0)");

    private enum QueueFilter { PENDING, IN_PROGRESS, DONE, ALL }
    private QueueFilter activeFilter = QueueFilter.PENDING;

    private final Timer refreshTimer;
    private final Timer elapsedTickTimer;
    private final List<Order> latestOrders = new ArrayList<>();
    private final List<ElapsedEntry> elapsedEntries = new ArrayList<>();

    private int previousPendingCount = -1;
    private boolean soundEnabled = true;
    private long focusedLcdOrderId = -1;
    private long focusedLcdUntilMs = 0L;
    private int lcdCycleTick = 0;

    public KitchenDashboard() {
        super("Slice & Serve | Kitchen Dashboard");
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setMinimumSize(new Dimension(1060, 720));
        setSize(1240, 820);
        setLocationRelativeTo(null);
        getContentPane().setBackground(Theme.BG);
        setLayout(new BorderLayout());

        add(buildHeader(), BorderLayout.NORTH);

        JPanel body = new JPanel(new BorderLayout(0, 14));
        body.setOpaque(false);
        body.setBorder(new EmptyBorder(18, 28, 22, 28));

        JPanel topControls = new JPanel(new BorderLayout(0, 12));
        topControls.setOpaque(false);
        topControls.add(buildMetrics(), BorderLayout.NORTH);
        topControls.add(buildToolbar(), BorderLayout.SOUTH);
        body.add(topControls, BorderLayout.NORTH);

        orderList.setOpaque(false);
        orderList.setLayout(new BoxLayout(orderList, BoxLayout.Y_AXIS));
        JScrollPane scroll = new JScrollPane(orderList);
        scroll.setBorder(null);
        scroll.getViewport().setOpaque(false);
        scroll.setOpaque(false);
        scroll.getVerticalScrollBar().setUnitIncrement(18);
        body.add(scroll, BorderLayout.CENTER);
        add(body, BorderLayout.CENTER);

        wireControls();
        populatePortList();
        connectSelectedPortAsync();

        refreshTimer = new Timer(2500, e -> refreshOrders());
        refreshTimer.start();

        elapsedTickTimer = new Timer(1000, e -> updateElapsedLabels());
        elapsedTickTimer.start();

        refreshOrders();
    }

    private JPanel buildHeader() {
        JPanel header = new JPanel(new BorderLayout(16, 0));
        header.setBackground(Theme.NAVY);
        header.setBorder(new EmptyBorder(16, 28, 16, 28));

        JPanel left = new JPanel(new GridLayout(2, 1, 0, 3));
        left.setOpaque(false);
        JLabel title = new JLabel("KITCHEN CONTROL");
        title.setFont(Theme.font(21, true));
        title.setForeground(Color.WHITE);
        JLabel sub = new JLabel("Live order queue  •  Lifecycle workflow & ESP32 LED + LCD sync");
        sub.setFont(Theme.font(12, false));
        sub.setForeground(new Color(190, 201, 220));
        left.add(title);
        left.add(sub);

        JPanel statusPills = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 0));
        statusPills.setOpaque(false);
        Theme.styleStatusPill(dbStatusLabel, Theme.AMBER, Theme.AMBER_TINT);
        Theme.styleStatusPill(espStatusLabel, Theme.AMBER, Theme.AMBER_TINT);
        statusPills.add(dbStatusLabel);
        statusPills.add(espStatusLabel);

        header.add(left, BorderLayout.WEST);
        header.add(statusPills, BorderLayout.EAST);
        return header;
    }

    private JPanel buildMetrics() {
        JPanel row = new JPanel(new GridLayout(1, 4, 14, 0));
        row.setOpaque(false);
        row.add(metricCard("PENDING ORDERS", pendingValue, Theme.ORANGE_TINT));
        row.add(metricCard("IN PROGRESS", inProgressValue, Theme.BLUE_TINT));
        row.add(metricCard("COMPLETED", completedValue, Theme.GREEN_TINT));
        row.add(metricCard("DECLINED", declinedValue, Theme.RED_TINT));
        return row;
    }

    private JLabel metricValue(String value) {
        JLabel l = new JLabel(value);
        l.setFont(Theme.font(26, true));
        l.setForeground(Theme.TEXT);
        return l;
    }

    private JPanel metricCard(String title, JLabel value, Color tint) {
        JPanel card = new JPanel(new BorderLayout(0, 5));
        card.setBackground(Color.WHITE);
        card.setBorder(BorderFactory.createCompoundBorder(
            BorderFactory.createLineBorder(Theme.BORDER),
            new EmptyBorder(12, 16, 12, 16)
        ));
        JLabel label = new JLabel(title);
        label.setFont(Theme.font(10, true));
        label.setForeground(Theme.MUTED);
        value.setOpaque(true);
        value.setBackground(tint);
        value.setBorder(new EmptyBorder(3, 9, 3, 9));
        card.add(label, BorderLayout.NORTH);
        card.add(value, BorderLayout.CENTER);
        return card;
    }

    private JPanel buildToolbar() {
        JPanel bar = new JPanel(new BorderLayout(12, 8));
        bar.setOpaque(false);

        JPanel filterPanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        filterPanel.setOpaque(false);
        filterPanel.add(filterPendingBtn);
        filterPanel.add(filterProgressBtn);
        filterPanel.add(filterDoneBtn);
        filterPanel.add(filterAllBtn);
        updateFilterButtons();

        JPanel rightTools = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        rightTools.setOpaque(false);
        JLabel portLbl = new JLabel("ESP32 Port:");
        portLbl.setFont(Theme.font(12, true));
        portLbl.setForeground(Theme.MUTED);
        portCombo.setFont(Theme.font(12, false));
        portCombo.setBackground(Color.WHITE);
        portCombo.setPreferredSize(new Dimension(100, 32));

        Theme.styleSecondaryButton(refreshPortsButton);
        Theme.styleSecondaryButton(reconnectButton);
        Theme.styleSecondaryButton(soundToggleButton);
        Theme.styleButton(salesButton, Theme.NAVY);
        salesButton.setBorder(new EmptyBorder(8, 14, 8, 14));

        rightTools.add(portLbl);
        rightTools.add(portCombo);
        rightTools.add(refreshPortsButton);
        rightTools.add(reconnectButton);
        rightTools.add(soundToggleButton);
        rightTools.add(salesButton);

        bar.add(filterPanel, BorderLayout.WEST);
        bar.add(rightTools, BorderLayout.EAST);
        return bar;
    }

    private void wireControls() {
        filterPendingBtn.addActionListener(e -> switchFilter(QueueFilter.PENDING));
        filterProgressBtn.addActionListener(e -> switchFilter(QueueFilter.IN_PROGRESS));
        filterDoneBtn.addActionListener(e -> switchFilter(QueueFilter.DONE));
        filterAllBtn.addActionListener(e -> switchFilter(QueueFilter.ALL));

        refreshPortsButton.addActionListener(e -> populatePortList());
        reconnectButton.addActionListener(e -> {
            Object sel = portCombo.getSelectedItem();
            if (sel != null && !sel.toString().startsWith("No ports")) {
                selectedPortName = sel.toString();
            }
            connectSelectedPortAsync();
        });
        portCombo.addActionListener(e -> {
            Object sel = portCombo.getSelectedItem();
            if (sel != null && !sel.toString().startsWith("No ports")) {
                String chosen = sel.toString();
                if (!chosen.equals(selectedPortName)) {
                    selectedPortName = chosen;
                    connectSelectedPortAsync();
                }
            }
        });
        soundToggleButton.addActionListener(e -> {
            soundEnabled = !soundEnabled;
            soundToggleButton.setText(soundEnabled ? "Sound: ON" : "Sound: OFF");
        });
        salesButton.addActionListener(e -> showSalesDialog());
    }

    private void switchFilter(QueueFilter filter) {
        activeFilter = filter;
        updateFilterButtons();
        renderOrders(latestOrders);
    }

    private void updateFilterButtons() {
        styleFilterButton(filterPendingBtn, activeFilter == QueueFilter.PENDING);
        styleFilterButton(filterProgressBtn, activeFilter == QueueFilter.IN_PROGRESS);
        styleFilterButton(filterDoneBtn, activeFilter == QueueFilter.DONE);
        styleFilterButton(filterAllBtn, activeFilter == QueueFilter.ALL);
    }

    private void styleFilterButton(JButton btn, boolean active) {
        if (active) {
            Theme.styleButton(btn, Theme.ORANGE_DARK);
            btn.setBorder(new EmptyBorder(8, 13, 8, 13));
        } else {
            Theme.styleSecondaryButton(btn);
        }
    }

    private void populatePortList() {
        String current = selectedPortName;
        portCombo.removeAllItems();
        SerialPort[] ports = SerialPort.getCommPorts();
        if (ports.length == 0) {
            portCombo.addItem("No ports found");
            return;
        }
        boolean foundCurrent = false;
        boolean foundDefault = false;
        for (SerialPort p : ports) {
            String name = p.getSystemPortName();
            portCombo.addItem(name);
            if (name.equalsIgnoreCase(current)) foundCurrent = true;
            if (name.equalsIgnoreCase(DEFAULT_PORT)) foundDefault = true;
        }
        if (foundCurrent) {
            portCombo.setSelectedItem(current);
        } else if (foundDefault) {
            portCombo.setSelectedItem(DEFAULT_PORT);
            selectedPortName = DEFAULT_PORT;
        } else {
            portCombo.setSelectedIndex(0);
            selectedPortName = ports[0].getSystemPortName();
        }
    }

    private void connectSelectedPortAsync() {
        final String portToOpen = selectedPortName;
        SwingUtilities.invokeLater(() -> {
            espStatusLabel.setText("● ESP32: Connecting (" + portToOpen + ")");
            Theme.styleStatusPill(espStatusLabel, Theme.AMBER, Theme.AMBER_TINT);
        });

        serialExecutor.submit(() -> {
            closeEspPortQuietly();
            try {
                SerialPort port = SerialPort.getCommPort(portToOpen);
                port.setBaudRate(115200);
                port.setComPortTimeouts(SerialPort.TIMEOUT_WRITE_BLOCKING, 0, 1000);
                if (port.openPort()) {
                    port.clearDTR();
                    port.clearRTS();
                    esp32 = port;
                    // Allow ESP32 bootloader to finish after serial open
                    try { Thread.sleep(1600); } catch (InterruptedException ignored) {}
                    String rx = readAvailableSerial(port);
                    final String statusText = rx.contains("ESP32_READY")
                        ? "● ESP32: Ready (" + portToOpen + ")"
                        : "● ESP32: Connected (" + portToOpen + ")";
                    SwingUtilities.invokeLater(() -> {
                        espStatusLabel.setText(statusText);
                        Theme.styleStatusPill(espStatusLabel, Theme.GREEN, Theme.GREEN_TINT);
                        syncEspHardware(latestOrders);
                    });
                } else {
                    SwingUtilities.invokeLater(() -> {
                        espStatusLabel.setText("● ESP32: Disconnected (" + portToOpen + ")");
                        Theme.styleStatusPill(espStatusLabel, Theme.RED, Theme.RED_TINT);
                    });
                }
            } catch (Exception ex) {
                SwingUtilities.invokeLater(() -> {
                    espStatusLabel.setText("● ESP32: Unavailable (" + portToOpen + ")");
                    Theme.styleStatusPill(espStatusLabel, Theme.RED, Theme.RED_TINT);
                });
            }
        });
    }

    private void closeEspPortQuietly() {
        lastSentLcdCommand = "";
        if (esp32 != null) {
            try {
                if (esp32.isOpen()) esp32.closePort();
            } catch (Exception ignored) {
            }
            esp32 = null;
        }
    }

    private void sendSerialCommandAsync(String command) {
        serialExecutor.submit(() -> writeSerialCommand(command));
    }

    private void sendLcdCommandIfChangedAsync(String lcdCommand) {
        serialExecutor.submit(() -> {
            if (lcdCommand.equals(lastSentLcdCommand)) return;
            if (writeSerialCommand(lcdCommand)) {
                lastSentLcdCommand = lcdCommand;
            }
        });
    }

    private boolean writeSerialCommand(String command) {
        if (esp32 == null || !esp32.isOpen()) {
            try {
                SerialPort candidate = SerialPort.getCommPort(selectedPortName);
                candidate.setBaudRate(115200);
                candidate.setComPortTimeouts(SerialPort.TIMEOUT_WRITE_BLOCKING, 0, 1000);
                if (candidate.openPort()) {
                    candidate.clearDTR();
                    candidate.clearRTS();
                    esp32 = candidate;
                    lastSentLcdCommand = "";
                    try { Thread.sleep(1600); } catch (InterruptedException ignored) {}
                    readAvailableSerial(candidate);
                    final String pName = selectedPortName;
                    SwingUtilities.invokeLater(() -> {
                        espStatusLabel.setText("● ESP32: Connected (" + pName + ")");
                        Theme.styleStatusPill(espStatusLabel, Theme.GREEN, Theme.GREEN_TINT);
                    });
                }
            } catch (Exception ignored) {
            }
        }
        if (esp32 != null && esp32.isOpen()) {
            try {
                byte[] bytes = (command + "\n").getBytes(StandardCharsets.UTF_8);
                int written = esp32.writeBytes(bytes, bytes.length);
                if (written < 0) {
                    closeEspPortQuietly();
                    SwingUtilities.invokeLater(() -> {
                        espStatusLabel.setText("● ESP32: Link lost");
                        Theme.styleStatusPill(espStatusLabel, Theme.RED, Theme.RED_TINT);
                    });
                    return false;
                }
                try { Thread.sleep(30); } catch (InterruptedException ignored) {}
                String rx = readAvailableSerial(esp32);
                if (rx.contains("ACK:")) {
                    final String pName = selectedPortName;
                    SwingUtilities.invokeLater(() -> {
                        espStatusLabel.setText("● ESP32: Active (" + pName + ")");
                        Theme.styleStatusPill(espStatusLabel, Theme.GREEN, Theme.GREEN_TINT);
                    });
                }
                return true;
            } catch (Exception ex) {
                closeEspPortQuietly();
                SwingUtilities.invokeLater(() -> {
                    espStatusLabel.setText("● ESP32: Link lost");
                    Theme.styleStatusPill(espStatusLabel, Theme.RED, Theme.RED_TINT);
                });
            }
        }
        return false;
    }

    private static String readAvailableSerial(SerialPort port) {
        try {
            int avail = port.bytesAvailable();
            if (avail > 0) {
                byte[] buf = new byte[Math.min(avail, 512)];
                int read = port.readBytes(buf, buf.length);
                if (read > 0) {
                    return new String(buf, 0, read, StandardCharsets.UTF_8).trim();
                }
            }
        } catch (Exception ignored) {
        }
        return "";
    }

    private void syncEspHardware(List<Order> orders) {
        boolean hasPending = false;
        for (Order o : orders) {
            if (o.status == PizzaData.OrderStatus.PENDING) {
                hasPending = true;
                break;
            }
        }
        sendSerialCommandAsync(hasPending ? "PENDING" : "STOP");

        Order target = selectOrderForLcd(orders);
        String lcdCmd;
        if (target == null) {
            lcdCmd = "LCD|Slice & Serve|No active orders";
        } else {
            String line1 = "#" + target.id + " " + target.status.label().toUpperCase();
            String line2 = target.buildLcdItemSummary();
            lcdCmd = "LCD|" + sanitizeLcdText(line1) + "|" + sanitizeLcdText(line2);
        }
        sendLcdCommandIfChangedAsync(lcdCmd);
    }

    private Order selectOrderForLcd(List<Order> orders) {
        long now = System.currentTimeMillis();
        if (focusedLcdOrderId > 0 && now < focusedLcdUntilMs) {
            for (Order o : orders) {
                if (o.id == focusedLcdOrderId) {
                    return o;
                }
            }
        }

        List<Order> activeOrders = new ArrayList<>();
        for (Order o : orders) {
            if (!o.status.isTerminal()) {
                activeOrders.add(o);
            }
        }
        if (activeOrders.isEmpty()) {
            return null;
        }
        int idx = (lcdCycleTick / 2) % activeOrders.size();
        lcdCycleTick++;
        return activeOrders.get(idx);
    }

    private static String sanitizeLcdText(String text) {
        if (text == null) return "";
        String cleaned = text
            .replace('|', '/')
            .replace('\r', ' ')
            .replace('\n', ' ')
            .replace("×", "x")
            .replace("₹", "Rs.")
            .replaceAll("[^\\x20-\\x7E]", "")
            .trim();
        if (cleaned.length() > 70) {
            return cleaned.substring(0, 70);
        }
        return cleaned;
    }

    private void refreshOrders() {
        new SwingWorker<List<Order>, Void>() {
            private Exception failure;

            @Override
            protected List<Order> doInBackground() {
                Map<Long, Order> orderMap = new LinkedHashMap<>();
                String sql =
                    "SELECT o.order_id, o.pizza_name, o.pizza_description, o.quantity, " +
                    "       o.base_price, o.toppings_total, o.discount_amount, o.gst_amount, " +
                    "       o.promo_code, o.total, o.status, o.accepted, o.declined, o.created_at, " +
                    "       CASE " +
                    "           WHEN o.status IN ('COMPLETED', 'DECLINED') OR o.declined = TRUE " +
                    "           THEN TIMESTAMPDIFF(SECOND, o.created_at, COALESCE(o.updated_at, NOW())) " +
                    "           ELSE TIMESTAMPDIFF(SECOND, o.created_at, NOW()) " +
                    "       END AS elapsed_seconds, " +
                    "       i.item_id, i.pizza_name AS item_pizza, i.size_name, i.crust_name, " +
                    "       i.quantity AS item_qty, i.toppings_summary, " +
                    "       t.topping_name " +
                    "FROM pizza_kitchen_db.kitchen_orders o " +
                    "LEFT JOIN pizza_kitchen_db.kitchen_order_items i ON o.order_id = i.order_id " +
                    "LEFT JOIN pizza_kitchen_db.kitchen_order_toppings t " +
                    "       ON t.order_id = o.order_id AND (t.item_id IS NULL OR t.item_id = i.item_id) " +
                    "ORDER BY o.order_id ASC, o.created_at ASC, i.item_id ASC, t.topping_name ASC";

                try (Connection con = DB.getConnection();
                     PreparedStatement ps = con.prepareStatement(sql);
                     ResultSet rs = ps.executeQuery()) {
                    long fetchTime = System.currentTimeMillis();
                    while (rs.next()) {
                        long orderId = rs.getLong("order_id");
                        Order o = orderMap.get(orderId);
                        if (o == null) {
                            o = new Order();
                            o.id = orderId;
                            o.pizza = rs.getString("pizza_name");
                            o.description = rs.getString("pizza_description");
                            o.quantity = rs.getInt("quantity");
                            o.base = rs.getDouble("base_price");
                            o.extras = rs.getDouble("toppings_total");
                            o.discount = rs.getDouble("discount_amount");
                            o.gst = rs.getDouble("gst_amount");
                            o.promoCode = rs.getString("promo_code");
                            o.total = rs.getDouble("total");
                            o.status = PizzaData.OrderStatus.fromRow(
                                rs.getString("status"),
                                rs.getBoolean("accepted"),
                                rs.getBoolean("declined")
                            );
                            o.created = rs.getTimestamp("created_at");
                            o.baseElapsedSeconds = Math.max(0, rs.getLong("elapsed_seconds"));
                            o.fetchedAtMs = fetchTime;
                            orderMap.put(orderId, o);
                        }

                        long itemId = rs.getLong("item_id");
                        if (!rs.wasNull() && itemId > 0) {
                            OrderItem item = o.itemsById.get(itemId);
                            if (item == null) {
                                item = new OrderItem();
                                item.pizza = rs.getString("item_pizza");
                                item.size = rs.getString("size_name");
                                item.crust = rs.getString("crust_name");
                                item.quantity = rs.getInt("item_qty");
                                item.toppingsSummary = rs.getString("toppings_summary");
                                o.itemsById.put(itemId, item);
                            }
                        }

                        String toppingName = rs.getString("topping_name");
                        if (toppingName != null && !toppingName.trim().isEmpty()) {
                            o.toppings.add(toppingName.trim());
                        }
                    }
                } catch (Exception ex) {
                    failure = ex;
                }
                return new ArrayList<>(orderMap.values());
            }

            @Override
            protected void done() {
                if (failure != null) {
                    failure.printStackTrace();
                    String msg = failure.getMessage() == null ? failure.getClass().getSimpleName() : failure.getMessage();
                    dbStatusLabel.setText("● DB: Error");
                    dbStatusLabel.setToolTipText(msg);
                    Theme.styleStatusPill(dbStatusLabel, Theme.RED, Theme.RED_TINT);
                    showDbErrorCard(msg);
                    return;
                }
                try {
                    List<Order> orders = get();
                    dbStatusLabel.setText("● DB: Connected");
                    dbStatusLabel.setToolTipText(null);
                    Theme.styleStatusPill(dbStatusLabel, Theme.GREEN, Theme.GREEN_TINT);

                    latestOrders.clear();
                    latestOrders.addAll(orders);

                    int pending = 0, inProgress = 0, completed = 0, declined = 0;
                    for (Order o : orders) {
                        if (o.status == PizzaData.OrderStatus.PENDING) pending++;
                        else if (o.status.isInProgress()) inProgress++;
                        else if (o.status == PizzaData.OrderStatus.COMPLETED) completed++;
                        else if (o.status == PizzaData.OrderStatus.DECLINED) declined++;
                    }

                    pendingValue.setText(String.valueOf(pending));
                    inProgressValue.setText(String.valueOf(inProgress));
                    completedValue.setText(String.valueOf(completed));
                    declinedValue.setText(String.valueOf(declined));

                    filterPendingBtn.setText("Pending (" + pending + ")");
                    filterProgressBtn.setText("In Progress (" + inProgress + ")");
                    filterDoneBtn.setText("Completed / Declined (" + (completed + declined) + ")");
                    filterAllBtn.setText("All (" + orders.size() + ")");

                    if (previousPendingCount >= 0 && pending > previousPendingCount) {
                        if (soundEnabled) {
                            playChimeAsync();
                        }
                        for (int i = orders.size() - 1; i >= 0; i--) {
                            if (orders.get(i).status == PizzaData.OrderStatus.PENDING) {
                                focusedLcdOrderId = orders.get(i).id;
                                focusedLcdUntilMs = System.currentTimeMillis() + LCD_FOCUS_HOLD_MS;
                                break;
                            }
                        }
                    }
                    previousPendingCount = pending;

                    syncEspHardware(orders);
                    renderOrders(orders);
                } catch (Exception ex) {
                    dbStatusLabel.setText("● DB: Refresh failed");
                    Theme.styleStatusPill(dbStatusLabel, Theme.RED, Theme.RED_TINT);
                }
            }
        }.execute();
    }

    private void playChimeAsync() {
        Thread chimeThread = new Thread(() -> {
            try {
                float sampleRate = 44100f;
                AudioFormat fmt = new AudioFormat(sampleRate, 16, 1, true, false);
                try (SourceDataLine line = AudioSystem.getSourceDataLine(fmt)) {
                    line.open(fmt);
                    line.start();
                    writeTone(line, sampleRate, 880.0, 110);
                    writeTone(line, sampleRate, 1174.66, 160);
                    line.drain();
                }
            } catch (Exception ex) {
                Toolkit.getDefaultToolkit().beep();
            }
        }, "order-chime");
        chimeThread.setDaemon(true);
        chimeThread.start();
    }

    private static void writeTone(SourceDataLine line, float sampleRate, double freqHz, int durationMs) {
        int samples = (int) (sampleRate * durationMs / 1000.0);
        byte[] buf = new byte[samples * 2];
        for (int i = 0; i < samples; i++) {
            double env = Math.min(1.0, i / (sampleRate * 0.015)) * Math.min(1.0, (samples - i) / (sampleRate * 0.03));
            short val = (short) (Math.sin(2.0 * Math.PI * freqHz * i / sampleRate) * 0.28 * env * Short.MAX_VALUE);
            buf[2 * i] = (byte) (val & 0xFF);
            buf[2 * i + 1] = (byte) ((val >> 8) & 0xFF);
        }
        line.write(buf, 0, buf.length);
    }

    private void showDbErrorCard(String msg) {
        orderList.removeAll();
        elapsedEntries.clear();
        JPanel card = new JPanel(new BorderLayout(0, 8));
        card.setBackground(Theme.RED_TINT);
        card.setBorder(BorderFactory.createCompoundBorder(
            BorderFactory.createLineBorder(Theme.RED),
            new EmptyBorder(20, 22, 20, 22)
        ));
        card.setMaximumSize(new Dimension(Integer.MAX_VALUE, 160));
        JLabel title = new JLabel("Database connection / query error");
        title.setFont(Theme.font(15, true));
        title.setForeground(Theme.RED);
        String safeMsg = msg.replace("<", "&lt;").replace(">", "&gt;");
        JLabel detail = new JLabel("<html><div style='width:720px'>" + safeMsg + "</div></html>");
        detail.setFont(Theme.font(12, false));
        detail.setForeground(Theme.TEXT);
        card.add(title, BorderLayout.NORTH);
        card.add(detail, BorderLayout.CENTER);
        orderList.add(card);
        orderList.revalidate();
        orderList.repaint();
    }

    private void renderOrders(List<Order> orders) {
        orderList.removeAll();
        elapsedEntries.clear();

        List<Order> filtered = new ArrayList<>();
        for (Order o : orders) {
            if (matchesFilter(o)) filtered.add(o);
        }

        if (filtered.isEmpty()) {
            JPanel empty = new JPanel(new GridLayout(2, 1, 0, 6));
            empty.setBackground(Color.WHITE);
            empty.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(Theme.BORDER),
                new EmptyBorder(42, 20, 42, 20)
            ));
            empty.setMaximumSize(new Dimension(Integer.MAX_VALUE, 150));
            String headline = orders.isEmpty()
                ? "No orders yet"
                : "Queue clear";
            String sub = orders.isEmpty()
                ? "Waiting for incoming customer orders..."
                : "No orders in this queue tab right now.";
            JLabel title = new JLabel(headline, SwingConstants.CENTER);
            title.setFont(Theme.font(16, true));
            title.setForeground(Theme.TEXT);
            JLabel text = new JLabel(sub, SwingConstants.CENTER);
            text.setFont(Theme.font(13, false));
            text.setForeground(Theme.MUTED);
            empty.add(title);
            empty.add(text);
            orderList.add(empty);
        } else {
            for (Order order : filtered) {
                JPanel card = orderCard(order);
                card.setAlignmentX(Component.LEFT_ALIGNMENT);
                orderList.add(card);
                orderList.add(Box.createVerticalStrut(10));
            }
        }
        orderList.revalidate();
        orderList.repaint();
    }

    private boolean matchesFilter(Order o) {
        switch (activeFilter) {
            case PENDING: return o.status == PizzaData.OrderStatus.PENDING;
            case IN_PROGRESS: return o.status.isInProgress();
            case DONE: return o.status.isTerminal();
            case ALL:
            default: return true;
        }
    }

    private Color accentForStatus(PizzaData.OrderStatus status) {
        switch (status) {
            case PENDING: return Theme.ORANGE;
            case ACCEPTED: return Theme.BLUE;
            case PREPARING: return Theme.PURPLE;
            case READY:
            case COMPLETED: return Theme.GREEN;
            case DECLINED: return Theme.RED;
            default: return Theme.BORDER;
        }
    }

    private JPanel orderCard(Order o) {
        JPanel card = new JPanel(new BorderLayout(14, 0));
        card.setBackground(Color.WHITE);
        card.setBorder(BorderFactory.createCompoundBorder(
            BorderFactory.createMatteBorder(1, 4, 1, 1, accentForStatus(o.status)),
            new EmptyBorder(14, 17, 14, 17)
        ));
        card.setMaximumSize(new Dimension(Integer.MAX_VALUE, 165));

        JPanel main = new JPanel(new BorderLayout(0, 7));
        main.setOpaque(false);

        JPanel top = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        top.setOpaque(false);
        JLabel id = new JLabel("ORDER #" + o.id);
        id.setFont(Theme.font(11, true));
        id.setForeground(Theme.MUTED);

        JLabel statusPill = new JLabel(o.status.label().toUpperCase());
        applyStatusPillColors(statusPill, o.status);

        JLabel elapsedLabel = new JLabel();
        elapsedLabel.setFont(Theme.font(11, true));
        ElapsedEntry entry = new ElapsedEntry(elapsedLabel, o.baseElapsedSeconds, o.fetchedAtMs, o.status);
        elapsedEntries.add(entry);
        styleElapsedLabel(entry);

        top.add(id);
        top.add(statusPill);
        top.add(elapsedLabel);

        JLabel name = new JLabel(o.pizza + "  ×  " + o.quantity);
        name.setFont(Theme.font(16, true));
        name.setForeground(Theme.TEXT);

        JLabel details = new JLabel(o.buildDetailsHtml());
        details.setFont(Theme.font(11, false));

        JPanel info = new JPanel(new BorderLayout(0, 4));
        info.setOpaque(false);
        info.add(name, BorderLayout.NORTH);
        info.add(details, BorderLayout.CENTER);

        main.add(top, BorderLayout.NORTH);
        main.add(info, BorderLayout.CENTER);
        card.add(main, BorderLayout.CENTER);

        JPanel right = new JPanel(new BorderLayout(0, 10));
        right.setOpaque(false);
        JLabel amount = new JLabel(String.format("₹%.2f", o.total), SwingConstants.RIGHT);
        amount.setFont(Theme.font(18, true));
        amount.setForeground(Theme.TEXT);
        right.add(amount, BorderLayout.NORTH);

        JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 7, 0));
        actions.setOpaque(false);
        buildActionButtons(o, actions);
        right.add(actions, BorderLayout.SOUTH);

        card.add(right, BorderLayout.EAST);
        return card;
    }

    private void buildActionButtons(Order o, JPanel actions) {
        switch (o.status) {
            case PENDING:
                JButton accept = actionBtn("Accept", Theme.GREEN);
                JButton decline = actionBtn("Decline", Theme.RED);
                accept.addActionListener(e -> updateOrderStatusAsync(o.id, PizzaData.OrderStatus.ACCEPTED, accept, decline));
                decline.addActionListener(e -> updateOrderStatusAsync(o.id, PizzaData.OrderStatus.DECLINED, decline, accept));
                actions.add(accept);
                actions.add(decline);
                break;
            case ACCEPTED:
                JButton prep = actionBtn("Start Preparing", Theme.BLUE);
                prep.addActionListener(e -> updateOrderStatusAsync(o.id, PizzaData.OrderStatus.PREPARING, prep));
                actions.add(prep);
                break;
            case PREPARING:
                JButton ready = actionBtn("Mark Ready", Theme.PURPLE);
                ready.addActionListener(e -> updateOrderStatusAsync(o.id, PizzaData.OrderStatus.READY, ready));
                actions.add(ready);
                break;
            case READY:
                JButton complete = actionBtn("Complete", Theme.GREEN);
                complete.addActionListener(e -> updateOrderStatusAsync(o.id, PizzaData.OrderStatus.COMPLETED, complete));
                actions.add(complete);
                break;
            default:
                JLabel done = new JLabel("Kitchen " + o.status.label().toLowerCase());
                done.setFont(Theme.font(11, true));
                done.setForeground(o.status == PizzaData.OrderStatus.DECLINED ? Theme.RED : Theme.GREEN);
                actions.add(done);
                break;
        }
    }

    private JButton actionBtn(String text, Color bg) {
        JButton b = new JButton(text);
        Theme.styleButton(b, bg);
        b.setBorder(new EmptyBorder(8, 13, 8, 13));
        return b;
    }

    private void applyStatusPillColors(JLabel pill, PizzaData.OrderStatus status) {
        switch (status) {
            case PENDING:
                Theme.styleStatusPill(pill, Theme.ORANGE_DARK, Theme.ORANGE_TINT);
                break;
            case ACCEPTED:
                Theme.styleStatusPill(pill, Theme.BLUE, Theme.BLUE_TINT);
                break;
            case PREPARING:
                Theme.styleStatusPill(pill, Theme.PURPLE, Theme.PURPLE_TINT);
                break;
            case READY:
            case COMPLETED:
                Theme.styleStatusPill(pill, Theme.GREEN, Theme.GREEN_TINT);
                break;
            case DECLINED:
                Theme.styleStatusPill(pill, Theme.RED, Theme.RED_TINT);
                break;
        }
    }

    private void updateElapsedLabels() {
        for (ElapsedEntry entry : elapsedEntries) {
            styleElapsedLabel(entry);
        }
    }

    private void styleElapsedLabel(ElapsedEntry entry) {
        long liveSeconds = entry.baseElapsedSeconds;
        if (!entry.status.isTerminal()) {
            liveSeconds += Math.max(0, (System.currentTimeMillis() - entry.fetchedAtMs) / 1000);
        }
        long mins = liveSeconds / 60;
        long secs = liveSeconds % 60;
        entry.label.setText(String.format("Wait: %dm %02ds", mins, secs));
        if (entry.status.isTerminal()) {
            entry.label.setForeground(Theme.MUTED);
        } else if (mins >= 10) {
            entry.label.setForeground(Theme.RED);
        } else if (mins >= 5) {
            entry.label.setForeground(Theme.AMBER);
        } else {
            entry.label.setForeground(Theme.MUTED);
        }
    }

    private void updateOrderStatusAsync(long orderId, PizzaData.OrderStatus nextStatus, JButton... buttonsToDisable) {
        for (JButton b : buttonsToDisable) b.setEnabled(false);

        new SwingWorker<Integer, Void>() {
            private Exception failure;

            @Override
            protected Integer doInBackground() {
                boolean accepted = nextStatus != PizzaData.OrderStatus.PENDING && nextStatus != PizzaData.OrderStatus.DECLINED;
                boolean declined = nextStatus == PizzaData.OrderStatus.DECLINED;
                String sql = "UPDATE pizza_kitchen_db.kitchen_orders " +
                             "SET status=?, accepted=?, declined=?, updated_at=CURRENT_TIMESTAMP WHERE order_id=?";
                try (Connection con = DB.getConnection(); PreparedStatement ps = con.prepareStatement(sql)) {
                    ps.setString(1, nextStatus.name());
                    ps.setBoolean(2, accepted);
                    ps.setBoolean(3, declined);
                    ps.setLong(4, orderId);
                    return ps.executeUpdate();
                } catch (Exception ex) {
                    failure = ex;
                    return 0;
                }
            }

            @Override
            protected void done() {
                if (failure != null) {
                    for (JButton b : buttonsToDisable) b.setEnabled(true);
                    JOptionPane.showMessageDialog(KitchenDashboard.this,
                        "Could not update order: " + failure.getMessage(),
                        "Database error", JOptionPane.ERROR_MESSAGE);
                    return;
                }
                focusedLcdOrderId = orderId;
                focusedLcdUntilMs = System.currentTimeMillis() + LCD_FOCUS_HOLD_MS;
                refreshOrders();
            }
        }.execute();
    }

    private void showSalesDialog() {
        JDialog dialog = new JDialog(this, "Daily Sales Summary & CSV Export", true);
        dialog.setSize(700, 520);
        dialog.setLocationRelativeTo(this);
        dialog.setLayout(new BorderLayout(0, 14));
        dialog.getContentPane().setBackground(Theme.BG);
        ((JPanel) dialog.getContentPane()).setBorder(new EmptyBorder(18, 22, 18, 22));

        LocalDate today = LocalDate.now();
        int todayCount = 0;
        int todayAcceptedOrCompleted = 0;
        int todayDeclined = 0;
        double todayRevenue = 0;
        Map<String, Integer> pizzaCounts = new LinkedHashMap<>();
        Map<String, Integer> toppingCounts = new LinkedHashMap<>();

        for (Order o : latestOrders) {
            boolean isToday = o.created != null &&
                o.created.toInstant().atZone(ZoneId.systemDefault()).toLocalDate().equals(today);
            if (!isToday) continue;
            todayCount++;
            if (o.status == PizzaData.OrderStatus.DECLINED) {
                todayDeclined++;
            } else {
                todayAcceptedOrCompleted++;
                todayRevenue += o.total;
                if (!o.itemsById.isEmpty()) {
                    for (OrderItem it : o.itemsById.values()) {
                        pizzaCounts.merge(it.pizza, it.quantity, Integer::sum);
                    }
                } else {
                    pizzaCounts.merge(o.pizza, o.quantity, Integer::sum);
                }
                for (String top : o.toppings) {
                    toppingCounts.merge(top, 1, Integer::sum);
                }
            }
        }

        double avg = todayAcceptedOrCompleted > 0 ? todayRevenue / todayAcceptedOrCompleted : 0;

        JPanel cards = new JPanel(new GridLayout(1, 4, 10, 0));
        cards.setOpaque(false);
        cards.add(metricCard("TODAY ORDERS", metricValue(String.valueOf(todayCount)), Theme.BLUE_TINT));
        cards.add(metricCard("REVENUE (TODAY)", metricValue(String.format("₹%.0f", todayRevenue)), Theme.GREEN_TINT));
        cards.add(metricCard("AVG ORDER", metricValue(String.format("₹%.0f", avg)), Theme.ORANGE_TINT));
        cards.add(metricCard("DECLINED", metricValue(String.valueOf(todayDeclined)), Theme.RED_TINT));
        dialog.add(cards, BorderLayout.NORTH);

        DefaultTableModel model = new DefaultTableModel(new Object[]{"Category", "Item", "Qty / Count"}, 0) {
            @Override public boolean isCellEditable(int row, int column) { return false; }
        };
        List<Map.Entry<String, Integer>> sortedPizzas = new ArrayList<>(pizzaCounts.entrySet());
        sortedPizzas.sort((a, b) -> Integer.compare(b.getValue(), a.getValue()));
        for (Map.Entry<String, Integer> e : sortedPizzas) {
            model.addRow(new Object[]{"Pizza", e.getKey(), e.getValue()});
        }
        List<Map.Entry<String, Integer>> sortedTops = new ArrayList<>(toppingCounts.entrySet());
        sortedTops.sort((a, b) -> Integer.compare(b.getValue(), a.getValue()));
        for (Map.Entry<String, Integer> e : sortedTops) {
            model.addRow(new Object[]{"Topping", e.getKey(), e.getValue()});
        }
        if (model.getRowCount() == 0) {
            model.addRow(new Object[]{"Info", "No non-declined orders recorded today", "-"});
        }

        JTable table = new JTable(model);
        table.setRowHeight(26);
        table.setFont(Theme.font(12, false));
        table.getTableHeader().setFont(Theme.font(12, true));
        JScrollPane tableScroll = new JScrollPane(table);
        tableScroll.setBorder(BorderFactory.createLineBorder(Theme.BORDER));
        dialog.add(tableScroll, BorderLayout.CENTER);

        JPanel footer = new JPanel(new BorderLayout());
        footer.setOpaque(false);
        JLabel note = new JLabel("Total records in history: " + latestOrders.size());
        note.setFont(Theme.font(12, false));
        note.setForeground(Theme.MUTED);

        JPanel btns = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        btns.setOpaque(false);
        JButton exportBtn = new JButton("Export All Orders to CSV");
        Theme.styleButton(exportBtn, Theme.GREEN);
        JButton closeBtn = new JButton("Close");
        Theme.styleSecondaryButton(closeBtn);

        exportBtn.addActionListener(e -> exportOrdersCsv(dialog));
        closeBtn.addActionListener(e -> dialog.dispose());
        btns.add(exportBtn);
        btns.add(closeBtn);

        footer.add(note, BorderLayout.WEST);
        footer.add(btns, BorderLayout.EAST);
        dialog.add(footer, BorderLayout.SOUTH);
        dialog.setVisible(true);
    }

    private void exportOrdersCsv(Component parent) {
        JFileChooser chooser = new JFileChooser();
        chooser.setSelectedFile(new File("slice_and_serve_orders.csv"));
        chooser.setFileFilter(new FileNameExtensionFilter("CSV files (*.csv)", "csv"));
        if (chooser.showSaveDialog(parent) != JFileChooser.APPROVE_OPTION) return;

        File file = chooser.getSelectedFile();
        if (!file.getName().toLowerCase().endsWith(".csv")) {
            file = new File(file.getParentFile(), file.getName() + ".csv");
        }
        final File targetFile = file;
        final List<Order> snapshot = new ArrayList<>(latestOrders);

        new SwingWorker<Void, Void>() {
            private Exception failure;

            @Override
            protected Void doInBackground() {
                try (BufferedWriter writer = new BufferedWriter(
                        new OutputStreamWriter(new FileOutputStream(targetFile), StandardCharsets.UTF_8))) {
                    writer.write("order_id,created_at,status,pizza_name,pizza_description,quantity,base_price,toppings_total,discount_amount,gst_amount,promo_code,total,toppings");
                    writer.newLine();
                    for (Order o : snapshot) {
                        StringBuilder line = new StringBuilder();
                        line.append(o.id).append(",");
                        line.append(csvEscape(o.created == null ? "" : o.created.toString())).append(",");
                        line.append(csvEscape(o.status.name())).append(",");
                        line.append(csvEscape(o.pizza)).append(",");
                        line.append(csvEscape(o.description)).append(",");
                        line.append(o.quantity).append(",");
                        line.append(String.format("%.2f", o.base)).append(",");
                        line.append(String.format("%.2f", o.extras)).append(",");
                        line.append(String.format("%.2f", o.discount)).append(",");
                        line.append(String.format("%.2f", o.gst)).append(",");
                        line.append(csvEscape(o.promoCode)).append(",");
                        line.append(String.format("%.2f", o.total)).append(",");
                        line.append(csvEscape(String.join("; ", o.toppings)));
                        writer.write(line.toString());
                        writer.newLine();
                    }
                } catch (Exception ex) {
                    failure = ex;
                }
                return null;
            }

            @Override
            protected void done() {
                if (failure != null) {
                    JOptionPane.showMessageDialog(parent, "CSV export failed: " + failure.getMessage(),
                        "Export error", JOptionPane.ERROR_MESSAGE);
                } else {
                    JOptionPane.showMessageDialog(parent, "Exported " + snapshot.size() + " orders to:\n" + targetFile.getAbsolutePath(),
                        "Export complete", JOptionPane.INFORMATION_MESSAGE);
                }
            }
        }.execute();
    }

    private static String csvEscape(String value) {
        if (value == null) return "";
        String escaped = value.replace("\"", "\"\"");
        if (escaped.contains(",") || escaped.contains("\"") || escaped.contains("\n")) {
            return "\"" + escaped + "\"";
        }
        return escaped;
    }

    private static class ElapsedEntry {
        final JLabel label;
        final long baseElapsedSeconds;
        final long fetchedAtMs;
        final PizzaData.OrderStatus status;

        ElapsedEntry(JLabel label, long baseElapsedSeconds, long fetchedAtMs, PizzaData.OrderStatus status) {
            this.label = label;
            this.baseElapsedSeconds = baseElapsedSeconds;
            this.fetchedAtMs = fetchedAtMs;
            this.status = status;
        }
    }

    private static class OrderItem {
        String pizza, size, crust, toppingsSummary;
        int quantity;
    }

    private static class Order {
        long id;
        String pizza, description, promoCode;
        int quantity;
        double base, extras, discount, gst, total;
        PizzaData.OrderStatus status = PizzaData.OrderStatus.PENDING;
        Timestamp created;
        long baseElapsedSeconds;
        long fetchedAtMs;
        final Map<Long, OrderItem> itemsById = new LinkedHashMap<>();
        final Set<String> toppings = new LinkedHashSet<>();

        String buildLcdItemSummary() {
            if (!itemsById.isEmpty()) {
                List<String> parts = new ArrayList<>();
                for (OrderItem it : itemsById.values()) {
                    parts.add(it.pizza + " x" + it.quantity);
                }
                return String.join(", ", parts);
            }
            return pizza + " x" + quantity;
        }

        String buildDetailsHtml() {
            StringBuilder sb = new StringBuilder("<html><span style='color:#5A6578'>");
            if (!itemsById.isEmpty()) {
                List<String> parts = new ArrayList<>();
                for (OrderItem it : itemsById.values()) {
                    String top = (it.toppingsSummary != null && !it.toppingsSummary.isEmpty())
                        ? " [" + it.toppingsSummary + "]"
                        : "";
                    parts.add(it.pizza + " (" + it.size + ", " + it.crust + ") ×" + it.quantity + top);
                }
                sb.append(String.join("  •  ", parts));
            } else {
                String topText = toppings.isEmpty() ? "No extra toppings" : String.join(" • ", toppings);
                if (description != null && !description.isEmpty() && !"Customer order".equals(description)) {
                    sb.append(description).append("  •  ");
                }
                sb.append(topText);
            }
            if (promoCode != null && !promoCode.isEmpty() && discount > 0) {
                sb.append("  •  Promo: ").append(promoCode).append(" (-₹").append(String.format("%.0f", discount)).append(")");
            }
            sb.append("</span><br><span style='color:#8D97A8'>");
            sb.append(created == null ? "" : created.toString());
            sb.append("</span></html>");
            return sb.toString();
        }
    }

    @Override
    public void dispose() {
        if (refreshTimer != null) refreshTimer.stop();
        if (elapsedTickTimer != null) elapsedTickTimer.stop();
        serialExecutor.submit(() -> {
            if (esp32 != null && esp32.isOpen()) {
                try {
                    byte[] lcdOff = "LCD|Slice & Serve|Kitchen Offline\n".getBytes(StandardCharsets.UTF_8);
                    esp32.writeBytes(lcdOff, lcdOff.length);
                    byte[] bytes = "STOP\n".getBytes(StandardCharsets.UTF_8);
                    esp32.writeBytes(bytes, bytes.length);
                } catch (Exception ignored) {
                }
                closeEspPortQuietly();
            }
        });
        serialExecutor.shutdown();
        super.dispose();
    }

    public static void main(String[] args) {
        try { UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName()); } catch (Exception ignored) {}
        SwingUtilities.invokeLater(() -> new KitchenDashboard().setVisible(true));
    }
}
