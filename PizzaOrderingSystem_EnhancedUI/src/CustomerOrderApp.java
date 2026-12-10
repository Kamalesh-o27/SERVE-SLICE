import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.io.BufferedWriter;
import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.sql.Timestamp;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JDialog;
import javax.swing.JEditorPane;
import javax.swing.JFileChooser;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTabbedPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;
import javax.swing.Timer;
import javax.swing.UIManager;
import javax.swing.border.EmptyBorder;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.filechooser.FileNameExtensionFilter;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;
import javax.swing.text.AbstractDocument;
import javax.swing.text.AttributeSet;
import javax.swing.text.BadLocationException;
import javax.swing.text.DocumentFilter;

public class CustomerOrderApp extends JFrame {
    private final JComboBox<String> pizzaBox = new JComboBox<>(PizzaData.PIZZAS.toArray(new String[0]));
    private final JComboBox<String> sizeBox = new JComboBox<>(PizzaData.SIZES.toArray(new String[0]));
    private final JComboBox<String> crustBox = new JComboBox<>(PizzaData.CRUSTS.toArray(new String[0]));
    private final JComboBox<Integer> quantityBox = new JComboBox<>(new Integer[]{1, 2, 3, 4, 5, 6});
    private final List<JCheckBox> toppingChecks = new ArrayList<>();
    private final List<JPanel> pizzaCardPanels = new ArrayList<>();
    private final List<JLabel> pizzaSelectedBadges = new ArrayList<>();

    private final JLabel itemPreviewLabel = new JLabel("Selected pizza: ₹149.00");
    private final JButton addToCartButton = new JButton("+ Add to Cart");

    private final List<CartItem> cart = new ArrayList<>();
    private final JPanel cartListPanel = new JPanel();
    private final JLabel cartCountLabel = new JLabel("Your Cart (0 pizzas)");

    private final JTextField promoField = new JTextField();
    private final JButton applyPromoButton = new JButton("Apply");
    private final JLabel promoFeedbackLabel = new JLabel("Codes: SLICE10, WELCOME50, FEAST100");
    private String appliedPromoCode = "";

    private final JTextField nameField = new JTextField();
    private final JTextField phoneField = new JTextField();
    private final JTextField addressField = new JTextField();
    private final JPanel lookupBanner = new JPanel(new BorderLayout(8, 0));
    private final JLabel lookupLabel = new JLabel();
    private final JButton useSavedButton = new JButton("Use last address");
    private String foundCustomerName = "";
    private String foundCustomerAddress = "";
    private String lastLookedUpPhone = "";

    private final JLabel subtotalValueLabel = new JLabel("₹0.00");
    private final JLabel toppingsValueLabel = new JLabel("₹0.00");
    private final JLabel discountValueLabel = new JLabel("-₹0.00");
    private final JLabel gstValueLabel = new JLabel("₹0.00");
    private final JLabel totalLabel = new JLabel("₹156.45");
    private final JButton placeButton = new JButton("Place order  →");

    private final JTabbedPane tabs = new JTabbedPane();
    private final JPanel activeBanner = new JPanel(new BorderLayout(12, 0));
    private final JLabel activeBannerText = new JLabel();
    private final JButton bannerBillButton = new JButton("View Bill");
    private final JButton viewTrackerButton = new JButton("Track Order");

    private final JTextField trackIdField = new JTextField();
    private final JButton trackSearchButton = new JButton("Check Status");
    private final JButton viewBillButton = new JButton("View / Print Bill");
    private final JLabel trackHeadline = new JLabel("Enter an Order ID or place an order to track it live.");
    private final JLabel trackSubline = new JLabel("Status updates refresh automatically every 2.5 seconds.");
    private final JPanel trackEtaBanner = new JPanel(new BorderLayout(12, 0));
    private final JLabel trackEtaLabel = new JLabel("Estimated Arrival: --");
    private final JLabel trackQueueLabel = new JLabel("");
    private final JLabel trackItemsLabel = new JLabel("");
    private final JLabel trackTotalLabel = new JLabel("");
    private final List<JLabel> stepPills = new ArrayList<>();
    private final JLabel declinedPill = new JLabel("ORDER DECLINED BY KITCHEN", SwingConstants.CENTER);

    private Long trackedOrderId = null;
    private final Timer trackTimer;

    public CustomerOrderApp() {
        super("Slice & Serve | Pizza Ordering");
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setMinimumSize(new Dimension(1080, 740));
        setSize(1240, 820);
        setLocationRelativeTo(null);
        setLayout(new BorderLayout());
        getContentPane().setBackground(Theme.BG);

        JPanel topWrapper = new JPanel(new BorderLayout());
        topWrapper.add(buildHeader(), BorderLayout.NORTH);
        topWrapper.add(buildActiveOrderBanner(), BorderLayout.SOUTH);
        add(topWrapper, BorderLayout.NORTH);

        tabs.setFont(Theme.font(13, true));
        tabs.setBackground(Theme.BG);
        tabs.addTab("  Build & Order  ", buildOrderPage());
        tabs.addTab("  Track Order  ", buildTrackingPage());
        add(tabs, BorderLayout.CENTER);

        installInputFilters();
        wireListeners();
        updatePizzaCardHighlights();
        refreshCartUI();
        updatePricing();

        trackTimer = new Timer(2500, e -> pollTrackedOrder());
    }

    private JPanel buildHeader() {
        JPanel header = new JPanel(new BorderLayout());
        header.setBackground(Theme.NAVY);
        header.setBorder(new EmptyBorder(16, 30, 16, 30));

        JPanel words = new JPanel(new GridLayout(2, 1, 0, 3));
        words.setOpaque(false);
        JLabel title = new JLabel("SLICE & SERVE");
        title.setFont(Theme.font(21, true));
        title.setForeground(Color.WHITE);
        JLabel sub = new JLabel("Stone-baked pizzas  •  Freshly made & delivered hot");
        sub.setFont(Theme.font(12, false));
        sub.setForeground(new Color(196, 205, 222));
        words.add(title);
        words.add(sub);
        header.add(words, BorderLayout.WEST);

        JLabel tag = new JLabel("CUSTOMER ORDER PORTAL");
        Theme.styleStatusPill(tag, Color.WHITE, Theme.NAVY_LIGHT);
        header.add(tag, BorderLayout.EAST);
        return header;
    }

    private JPanel buildActiveOrderBanner() {
        activeBanner.setBackground(Theme.ORANGE_TINT);
        activeBanner.setBorder(BorderFactory.createCompoundBorder(
            BorderFactory.createMatteBorder(0, 0, 1, 0, Theme.ORANGE),
            new EmptyBorder(8, 30, 8, 30)
        ));
        activeBannerText.setFont(Theme.font(12, true));
        activeBannerText.setForeground(Theme.TEXT);
        Theme.styleSecondaryButton(bannerBillButton);
        bannerBillButton.setBorder(BorderFactory.createCompoundBorder(
            BorderFactory.createLineBorder(Theme.BORDER),
            new EmptyBorder(5, 11, 5, 11)
        ));
        Theme.styleButton(viewTrackerButton, Theme.ORANGE_DARK);
        viewTrackerButton.setBorder(new EmptyBorder(6, 12, 6, 12));
        viewTrackerButton.addActionListener(e -> tabs.setSelectedIndex(1));

        JPanel bannerActions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        bannerActions.setOpaque(false);
        bannerActions.add(bannerBillButton);
        bannerActions.add(viewTrackerButton);

        activeBanner.add(activeBannerText, BorderLayout.CENTER);
        activeBanner.add(bannerActions, BorderLayout.EAST);
        activeBanner.setVisible(false);
        return activeBanner;
    }

    private JPanel buildOrderPage() {
        JPanel page = new JPanel(new BorderLayout(22, 0));
        page.setOpaque(false);
        page.setBorder(new EmptyBorder(18, 28, 22, 28));
        page.add(buildMenuPanel(), BorderLayout.CENTER);
        page.add(buildCheckoutPanel(), BorderLayout.EAST);
        return page;
    }

    private JPanel buildMenuPanel() {
        JPanel panel = new JPanel(new BorderLayout(0, 14));
        panel.setOpaque(false);

        JLabel heading = new JLabel("Build your pizza");
        heading.setFont(Theme.font(24, true));
        heading.setForeground(Theme.TEXT);
        JLabel hint = new JLabel("Select a pizza card, customize size, crust & toppings, then add to your cart.");
        hint.setFont(Theme.font(13, false));
        hint.setForeground(Theme.MUTED);
        JPanel headingBox = new JPanel(new GridLayout(2, 1, 0, 4));
        headingBox.setOpaque(false);
        headingBox.add(heading);
        headingBox.add(hint);
        panel.add(headingBox, BorderLayout.NORTH);

        JPanel content = new JPanel(new BorderLayout(0, 14));
        content.setOpaque(false);
        content.add(buildPizzaCards(), BorderLayout.NORTH);
        content.add(buildCustomizerPanel(), BorderLayout.CENTER);
        panel.add(content, BorderLayout.CENTER);
        return panel;
    }

    private JPanel buildPizzaCards() {
        JPanel cards = new JPanel(new GridLayout(2, 3, 12, 12));
        cards.setOpaque(false);
        pizzaCardPanels.clear();
        pizzaSelectedBadges.clear();

        for (String pizza : PizzaData.PIZZAS) {
            JPanel card = new JPanel(new BorderLayout(0, 8));
            card.setBackground(Color.WHITE);
            card.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(Theme.BORDER),
                new EmptyBorder(13, 14, 13, 14)
            ));

            JPanel topRow = new JPanel(new BorderLayout());
            topRow.setOpaque(false);
            JLabel priceBadge = new JLabel(String.format("₹%.0f", PizzaData.basePrice(pizza)));
            Theme.styleStatusPill(priceBadge, Theme.NAVY, new Color(238, 242, 248));
            JLabel selectedBadge = new JLabel("SELECTED");
            Theme.styleStatusPill(selectedBadge, Color.WHITE, Theme.ORANGE_DARK);
            selectedBadge.setFont(Theme.font(9, true));
            selectedBadge.setBorder(new EmptyBorder(3, 7, 3, 7));
            selectedBadge.setVisible(false);
            topRow.add(priceBadge, BorderLayout.WEST);
            topRow.add(selectedBadge, BorderLayout.EAST);

            JLabel name = new JLabel(pizza);
            name.setFont(Theme.font(15, true));
            name.setForeground(Theme.TEXT);

            JLabel tagline = new JLabel(PizzaData.pizzaTagline(pizza));
            tagline.setFont(Theme.font(11, false));
            tagline.setForeground(Theme.MUTED);

            JPanel info = new JPanel(new GridLayout(2, 1, 0, 3));
            info.setOpaque(false);
            info.add(name);
            info.add(tagline);

            card.add(topRow, BorderLayout.NORTH);
            card.add(info, BorderLayout.CENTER);
            card.setCursor(new Cursor(Cursor.HAND_CURSOR));
            card.putClientProperty("pizzaName", pizza);
            card.addMouseListener(new MouseAdapter() {
                @Override
                public void mouseClicked(MouseEvent e) {
                    pizzaBox.setSelectedItem(pizza);
                }
            });

            pizzaCardPanels.add(card);
            pizzaSelectedBadges.add(selectedBadge);
            cards.add(card);
        }
        return cards;
    }

    private void updatePizzaCardHighlights() {
        String selected = (String) pizzaBox.getSelectedItem();
        for (int i = 0; i < pizzaCardPanels.size(); i++) {
            JPanel card = pizzaCardPanels.get(i);
            JLabel badge = pizzaSelectedBadges.get(i);
            String name = (String) card.getClientProperty("pizzaName");
            boolean isSelected = name != null && name.equals(selected);
            card.setBackground(isSelected ? Theme.ORANGE_TINT : Color.WHITE);
            badge.setVisible(isSelected);
            card.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(isSelected ? Theme.ORANGE : Theme.BORDER, isSelected ? 2 : 1),
                new EmptyBorder(isSelected ? 12 : 13, isSelected ? 13 : 14, isSelected ? 12 : 13, isSelected ? 13 : 14)
            ));
        }
    }

    private JPanel buildCustomizerPanel() {
        JPanel box = new JPanel(new BorderLayout(0, 12));
        box.setBackground(Color.WHITE);
        box.setBorder(BorderFactory.createCompoundBorder(
            BorderFactory.createLineBorder(Theme.BORDER),
            new EmptyBorder(15, 17, 15, 17)
        ));

        JPanel optionsRow = new JPanel(new GridLayout(1, 3, 12, 0));
        optionsRow.setOpaque(false);
        addLabeledCombo(optionsRow, "Size (Regular +₹0, Med +₹70, Lrg +₹140)", sizeBox);
        addLabeledCombo(optionsRow, "Crust", crustBox);
        addLabeledCombo(optionsRow, "Quantity", quantityBox);
        box.add(optionsRow, BorderLayout.NORTH);

        JPanel toppingsBox = new JPanel(new BorderLayout(0, 8));
        toppingsBox.setOpaque(false);
        JLabel title = new JLabel("Extra toppings");
        title.setFont(Theme.font(14, true));
        title.setForeground(Theme.TEXT);
        toppingsBox.add(title, BorderLayout.NORTH);

        JPanel grid = new JPanel(new GridLayout(3, 2, 10, 6));
        grid.setOpaque(false);
        for (String topping : PizzaData.TOPPINGS) {
            JCheckBox cb = new JCheckBox(topping + "  (+₹" + (int) PizzaData.toppingPrice(topping) + ")");
            cb.setOpaque(false);
            cb.setFont(Theme.font(12, false));
            cb.setForeground(Theme.TEXT);
            toppingChecks.add(cb);
            grid.add(cb);
        }
        toppingsBox.add(grid, BorderLayout.CENTER);
        box.add(toppingsBox, BorderLayout.CENTER);

        JPanel footer = new JPanel(new BorderLayout(12, 0));
        footer.setOpaque(false);
        footer.setBorder(BorderFactory.createCompoundBorder(
            BorderFactory.createMatteBorder(1, 0, 0, 0, Theme.BORDER),
            new EmptyBorder(10, 0, 0, 0)
        ));
        itemPreviewLabel.setFont(Theme.font(14, true));
        itemPreviewLabel.setForeground(Theme.NAVY);
        Theme.styleButton(addToCartButton, Theme.NAVY_LIGHT);
        footer.add(itemPreviewLabel, BorderLayout.WEST);
        footer.add(addToCartButton, BorderLayout.EAST);
        box.add(footer, BorderLayout.SOUTH);
        return box;
    }

    private void addLabeledCombo(JPanel parent, String label, JComboBox<?> combo) {
        JPanel p = new JPanel(new BorderLayout(0, 4));
        p.setOpaque(false);
        JLabel l = new JLabel(label);
        l.setFont(Theme.font(11, true));
        l.setForeground(Theme.MUTED);
        combo.setFont(Theme.font(12, false));
        combo.setBackground(Color.WHITE);
        p.add(l, BorderLayout.NORTH);
        p.add(combo, BorderLayout.CENTER);
        parent.add(p);
    }

    private JPanel buildCheckoutPanel() {
        JPanel form = new JPanel(new BorderLayout(0, 12));
        form.setBackground(Color.WHITE);
        form.setBorder(BorderFactory.createCompoundBorder(
            BorderFactory.createLineBorder(Theme.BORDER),
            new EmptyBorder(16, 18, 16, 18)
        ));
        form.setPreferredSize(new Dimension(400, 0));

        JPanel cartSection = new JPanel(new BorderLayout(0, 6));
        cartSection.setOpaque(false);
        cartCountLabel.setFont(Theme.font(15, true));
        cartCountLabel.setForeground(Theme.TEXT);
        cartSection.add(cartCountLabel, BorderLayout.NORTH);

        cartListPanel.setLayout(new BoxLayout(cartListPanel, BoxLayout.Y_AXIS));
        cartListPanel.setOpaque(false);
        JScrollPane cartScroll = new JScrollPane(cartListPanel);
        cartScroll.setPreferredSize(new Dimension(350, 125));
        cartScroll.setBorder(BorderFactory.createLineBorder(Theme.BORDER));
        cartScroll.getViewport().setBackground(Theme.BG);
        cartSection.add(cartScroll, BorderLayout.CENTER);
        form.add(cartSection, BorderLayout.NORTH);

        JPanel middle = new JPanel();
        middle.setLayout(new BoxLayout(middle, BoxLayout.Y_AXIS));
        middle.setOpaque(false);

        JPanel fields = new JPanel(new GridLayout(0, 1, 0, 7));
        fields.setOpaque(false);
        addField(fields, "Phone number (10 digits)", phoneField);

        lookupBanner.setBackground(Theme.GREEN_TINT);
        lookupBanner.setBorder(BorderFactory.createCompoundBorder(
            BorderFactory.createLineBorder(Theme.GREEN),
            new EmptyBorder(6, 8, 6, 8)
        ));
        lookupLabel.setFont(Theme.font(11, true));
        lookupLabel.setForeground(Theme.GREEN);
        Theme.styleButton(useSavedButton, Theme.GREEN);
        useSavedButton.setBorder(new EmptyBorder(5, 9, 5, 9));
        useSavedButton.setFont(Theme.font(11, true));
        lookupBanner.add(lookupLabel, BorderLayout.CENTER);
        lookupBanner.add(useSavedButton, BorderLayout.EAST);
        lookupBanner.setVisible(false);

        addField(fields, "Customer name", nameField);
        addField(fields, "Delivery address", addressField);

        JPanel promoWrap = new JPanel(new BorderLayout(6, 4));
        promoWrap.setOpaque(false);
        JLabel promoTitle = new JLabel("Promo code");
        promoTitle.setFont(Theme.font(11, true));
        promoTitle.setForeground(Theme.MUTED);
        Theme.styleInput(promoField);
        Theme.styleSecondaryButton(applyPromoButton);
        promoFeedbackLabel.setFont(Theme.font(11, false));
        promoFeedbackLabel.setForeground(Theme.MUTED);
        JPanel promoInputRow = new JPanel(new BorderLayout(6, 0));
        promoInputRow.setOpaque(false);
        promoInputRow.add(promoField, BorderLayout.CENTER);
        promoInputRow.add(applyPromoButton, BorderLayout.EAST);
        promoWrap.add(promoTitle, BorderLayout.NORTH);
        promoWrap.add(promoInputRow, BorderLayout.CENTER);
        promoWrap.add(promoFeedbackLabel, BorderLayout.SOUTH);

        middle.add(fields);
        middle.add(Box.createVerticalStrut(6));
        middle.add(lookupBanner);
        middle.add(Box.createVerticalStrut(8));
        middle.add(promoWrap);

        JScrollPane midScroll = new JScrollPane(middle);
        midScroll.setBorder(null);
        midScroll.getViewport().setBackground(Color.WHITE);
        midScroll.getVerticalScrollBar().setUnitIncrement(14);
        form.add(midScroll, BorderLayout.CENTER);

        JPanel bottom = new JPanel(new BorderLayout(0, 10));
        bottom.setOpaque(false);
        bottom.setBorder(BorderFactory.createCompoundBorder(
            BorderFactory.createMatteBorder(1, 0, 0, 0, Theme.BORDER),
            new EmptyBorder(10, 0, 0, 0)
        ));

        JPanel breakdown = new JPanel(new GridLayout(0, 2, 6, 3));
        breakdown.setOpaque(false);
        addBreakdownRow(breakdown, "Pizzas & Crust", subtotalValueLabel, Theme.TEXT);
        addBreakdownRow(breakdown, "Toppings", toppingsValueLabel, Theme.TEXT);
        addBreakdownRow(breakdown, "Discount", discountValueLabel, Theme.GREEN);
        addBreakdownRow(breakdown, "GST (5%)", gstValueLabel, Theme.MUTED);

        JPanel totalRow = new JPanel(new BorderLayout());
        totalRow.setOpaque(false);
        JLabel totalCaption = new JLabel("GRAND TOTAL");
        totalCaption.setFont(Theme.font(11, true));
        totalCaption.setForeground(Theme.MUTED);
        totalLabel.setFont(Theme.font(22, true));
        totalLabel.setForeground(Theme.ORANGE_DARK);
        totalRow.add(totalCaption, BorderLayout.WEST);
        totalRow.add(totalLabel, BorderLayout.EAST);

        Theme.styleButton(placeButton, Theme.ORANGE);
        bottom.add(breakdown, BorderLayout.NORTH);
        bottom.add(totalRow, BorderLayout.CENTER);
        bottom.add(placeButton, BorderLayout.SOUTH);
        form.add(bottom, BorderLayout.SOUTH);

        return form;
    }

    private void addBreakdownRow(JPanel grid, String label, JLabel valueLabel, Color valueColor) {
        JLabel left = new JLabel(label);
        left.setFont(Theme.font(11, false));
        left.setForeground(Theme.MUTED);
        valueLabel.setFont(Theme.font(12, true));
        valueLabel.setForeground(valueColor);
        valueLabel.setHorizontalAlignment(SwingConstants.RIGHT);
        grid.add(left);
        grid.add(valueLabel);
    }

    private void addField(JPanel panel, String label, JTextField field) {
        JPanel group = new JPanel(new BorderLayout(0, 4));
        group.setOpaque(false);
        JLabel l = new JLabel(label);
        l.setFont(Theme.font(11, true));
        l.setForeground(Theme.MUTED);
        Theme.styleInput(field);
        group.add(l, BorderLayout.NORTH);
        group.add(field, BorderLayout.CENTER);
        panel.add(group);
    }

    private JPanel buildTrackingPage() {
        JPanel page = new JPanel(new BorderLayout(0, 18));
        page.setOpaque(false);
        page.setBorder(new EmptyBorder(26, 40, 30, 40));

        JPanel searchBar = new JPanel(new BorderLayout(12, 0));
        searchBar.setBackground(Color.WHITE);
        searchBar.setBorder(BorderFactory.createCompoundBorder(
            BorderFactory.createLineBorder(Theme.BORDER),
            new EmptyBorder(14, 18, 14, 18)
        ));
        JLabel lbl = new JLabel("Order ID:");
        lbl.setFont(Theme.font(13, true));
        lbl.setForeground(Theme.TEXT);
        Theme.styleInput(trackIdField);
        trackIdField.setPreferredSize(new Dimension(200, 36));
        Theme.styleButton(trackSearchButton, Theme.NAVY);
        JPanel left = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 0));
        left.setOpaque(false);
        left.add(lbl);
        left.add(trackIdField);
        left.add(trackSearchButton);
        searchBar.add(left, BorderLayout.WEST);

        JLabel autoNote = new JLabel("Auto-refreshes every 2.5s");
        autoNote.setFont(Theme.font(11, true));
        autoNote.setForeground(Theme.MUTED);
        searchBar.add(autoNote, BorderLayout.EAST);
        page.add(searchBar, BorderLayout.NORTH);

        JPanel card = new JPanel(new BorderLayout(0, 18));
        card.setBackground(Color.WHITE);
        card.setBorder(BorderFactory.createCompoundBorder(
            BorderFactory.createLineBorder(Theme.BORDER),
            new EmptyBorder(24, 26, 24, 26)
        ));

        JPanel headerArea = new JPanel(new BorderLayout(0, 14));
        headerArea.setOpaque(false);

        JPanel titleBox = new JPanel(new GridLayout(2, 1, 0, 5));
        titleBox.setOpaque(false);
        trackHeadline.setFont(Theme.font(20, true));
        trackHeadline.setForeground(Theme.TEXT);
        trackSubline.setFont(Theme.font(13, false));
        trackSubline.setForeground(Theme.MUTED);
        titleBox.add(trackHeadline);
        titleBox.add(trackSubline);
        headerArea.add(titleBox, BorderLayout.NORTH);

        trackEtaBanner.setBackground(Theme.ORANGE_TINT);
        trackEtaBanner.setBorder(BorderFactory.createCompoundBorder(
            BorderFactory.createLineBorder(Theme.ORANGE),
            new EmptyBorder(10, 14, 10, 14)
        ));
        trackEtaLabel.setFont(Theme.font(13, true));
        trackEtaLabel.setForeground(Theme.TEXT);
        Theme.styleStatusPill(trackQueueLabel, Theme.NAVY, Color.WHITE);
        trackEtaBanner.add(trackEtaLabel, BorderLayout.WEST);
        trackEtaBanner.add(trackQueueLabel, BorderLayout.EAST);
        trackEtaBanner.setVisible(false);
        headerArea.add(trackEtaBanner, BorderLayout.SOUTH);

        card.add(headerArea, BorderLayout.NORTH);

        JPanel stepsRow = new JPanel(new GridLayout(1, 5, 10, 0));
        stepsRow.setOpaque(false);
        stepPills.clear();
        PizzaData.OrderStatus[] pipeline = {
            PizzaData.OrderStatus.PENDING,
            PizzaData.OrderStatus.ACCEPTED,
            PizzaData.OrderStatus.PREPARING,
            PizzaData.OrderStatus.READY,
            PizzaData.OrderStatus.COMPLETED
        };
        for (PizzaData.OrderStatus st : pipeline) {
            JLabel pill = new JLabel(st.label(), SwingConstants.CENTER);
            Theme.styleStatusPill(pill, Theme.MUTED, Theme.BG);
            pill.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(Theme.BORDER),
                new EmptyBorder(12, 8, 12, 8)
            ));
            stepPills.add(pill);
            stepsRow.add(pill);
        }

        JPanel stepsContainer = new JPanel(new BorderLayout(0, 10));
        stepsContainer.setOpaque(false);
        stepsContainer.add(stepsRow, BorderLayout.CENTER);
        Theme.styleStatusPill(declinedPill, Theme.RED, Theme.RED_TINT);
        declinedPill.setBorder(BorderFactory.createCompoundBorder(
            BorderFactory.createLineBorder(Theme.RED),
            new EmptyBorder(10, 12, 10, 12)
        ));
        declinedPill.setVisible(false);
        stepsContainer.add(declinedPill, BorderLayout.SOUTH);
        card.add(stepsContainer, BorderLayout.CENTER);

        JPanel detailsBox = new JPanel(new BorderLayout(12, 6));
        detailsBox.setOpaque(false);
        detailsBox.setBorder(BorderFactory.createCompoundBorder(
            BorderFactory.createMatteBorder(1, 0, 0, 0, Theme.BORDER),
            new EmptyBorder(14, 0, 0, 0)
        ));
        trackItemsLabel.setFont(Theme.font(13, false));
        trackItemsLabel.setForeground(Theme.TEXT);
        trackTotalLabel.setFont(Theme.font(15, true));
        trackTotalLabel.setForeground(Theme.ORANGE_DARK);

        Theme.styleSecondaryButton(viewBillButton);
        viewBillButton.setEnabled(false);

        JPanel detailsRight = new JPanel(new FlowLayout(FlowLayout.RIGHT, 12, 0));
        detailsRight.setOpaque(false);
        detailsRight.add(trackTotalLabel);
        detailsRight.add(viewBillButton);

        detailsBox.add(trackItemsLabel, BorderLayout.CENTER);
        detailsBox.add(detailsRight, BorderLayout.EAST);
        card.add(detailsBox, BorderLayout.SOUTH);

        page.add(card, BorderLayout.CENTER);
        return page;
    }

    private void installInputFilters() {
        setLengthFilter(nameField, 100, false);
        setLengthFilter(phoneField, 10, true);
        setLengthFilter(addressField, 500, false);
        setLengthFilter(promoField, 32, false);
        setLengthFilter(trackIdField, 15, true);
    }

    private void setLengthFilter(JTextField field, int maxLen, boolean digitsOnly) {
        ((AbstractDocument) field.getDocument()).setDocumentFilter(new DocumentFilter() {
            @Override
            public void replace(FilterBypass fb, int offset, int length, String text, AttributeSet attrs)
                    throws BadLocationException {
                String clean = text == null ? "" : (digitsOnly ? text.replaceAll("[^0-9]", "") : text);
                int currentLen = fb.getDocument().getLength();
                int allowed = maxLen - (currentLen - length);
                if (allowed <= 0) return;
                if (clean.length() > allowed) clean = clean.substring(0, allowed);
                super.replace(fb, offset, length, clean, attrs);
            }
        });
    }

    private void wireListeners() {
        pizzaBox.addActionListener(e -> {
            updatePizzaCardHighlights();
            updatePricing();
        });
        sizeBox.addActionListener(e -> updatePricing());
        crustBox.addActionListener(e -> updatePricing());
        quantityBox.addActionListener(e -> updatePricing());
        for (JCheckBox cb : toppingChecks) cb.addActionListener(e -> updatePricing());

        addToCartButton.addActionListener(e -> addCurrentItemToCart());
        applyPromoButton.addActionListener(e -> applyPromo());
        placeButton.addActionListener(e -> placeOrder());

        phoneField.getDocument().addDocumentListener(new DocumentListener() {
            public void insertUpdate(DocumentEvent e) { onPhoneChanged(); }
            public void removeUpdate(DocumentEvent e) { onPhoneChanged(); }
            public void changedUpdate(DocumentEvent e) { onPhoneChanged(); }
        });

        useSavedButton.addActionListener(e -> {
            if (!foundCustomerName.isEmpty()) nameField.setText(foundCustomerName);
            if (!foundCustomerAddress.isEmpty()) addressField.setText(foundCustomerAddress);
            lookupBanner.setVisible(false);
        });

        trackSearchButton.addActionListener(e -> {
            String raw = trackIdField.getText().trim();
            if (raw.isEmpty()) return;
            try {
                startTracking(Long.parseLong(raw));
            } catch (NumberFormatException ex) {
                JOptionPane.showMessageDialog(this, "Enter a valid numeric Order ID.");
            }
        });

        viewBillButton.addActionListener(e -> {
            if (trackedOrderId != null) {
                loadAndShowReceiptAsync(trackedOrderId, false);
            }
        });

        bannerBillButton.addActionListener(e -> {
            if (trackedOrderId != null) {
                loadAndShowReceiptAsync(trackedOrderId, false);
            }
        });
    }

    private CartItem buildCurrentSelectionItem() {
        String pizza = (String) pizzaBox.getSelectedItem();
        String size = (String) sizeBox.getSelectedItem();
        String crust = (String) crustBox.getSelectedItem();
        int qty = (Integer) quantityBox.getSelectedItem();
        List<String> toppings = new ArrayList<>();
        double toppingUnit = 0;
        for (JCheckBox cb : toppingChecks) {
            if (cb.isSelected()) {
                String t = cb.getText().split("  \\(")[0];
                toppings.add(t);
                toppingUnit += PizzaData.toppingPrice(t);
            }
        }
        double unitBase = PizzaData.basePrice(pizza)
            + PizzaData.sizeSurcharge(size)
            + PizzaData.crustSurcharge(crust);
        return new CartItem(pizza, size, crust, qty, unitBase, toppingUnit, toppings);
    }

    private void addCurrentItemToCart() {
        CartItem item = buildCurrentSelectionItem();
        cart.add(item);
        for (JCheckBox cb : toppingChecks) cb.setSelected(false);
        quantityBox.setSelectedItem(1);
        refreshCartUI();
        updatePricing();
    }

    private void refreshCartUI() {
        cartListPanel.removeAll();
        int totalQty = 0;
        for (CartItem item : cart) totalQty += item.quantity;
        cartCountLabel.setText("Your Cart (" + totalQty + (totalQty == 1 ? " pizza)" : " pizzas)"));

        if (cart.isEmpty()) {
            JLabel empty = new JLabel("<html><div style='padding:10px;color:#737D8F'>Cart is empty — click <b>+ Add to Cart</b> to bundle multiple pizzas, or click <b>Place order</b> to order your current selection directly.</div></html>");
            empty.setFont(Theme.font(11, false));
            cartListPanel.add(empty);
        } else {
            for (int i = 0; i < cart.size(); i++) {
                final int idx = i;
                CartItem item = cart.get(i);
                JPanel row = new JPanel(new BorderLayout(6, 2));
                row.setBackground(Color.WHITE);
                row.setBorder(BorderFactory.createCompoundBorder(
                    BorderFactory.createMatteBorder(0, 0, 1, 0, Theme.BORDER),
                    new EmptyBorder(6, 8, 6, 8)
                ));
                row.setMaximumSize(new Dimension(Integer.MAX_VALUE, 58));

                JLabel title = new JLabel(item.pizza + " (" + item.size + ", " + item.crust + ") × " + item.quantity);
                title.setFont(Theme.font(11, true));
                title.setForeground(Theme.TEXT);
                String topText = item.toppings.isEmpty() ? "No extra toppings" : String.join(", ", item.toppings);
                JLabel sub = new JLabel(topText + "  •  " + String.format("₹%.2f", item.lineTotal()));
                sub.setFont(Theme.font(10, false));
                sub.setForeground(Theme.MUTED);

                JPanel info = new JPanel(new GridLayout(2, 1, 0, 1));
                info.setOpaque(false);
                info.add(title);
                info.add(sub);

                JButton remove = new JButton("Remove");
                remove.setFont(Theme.font(10, true));
                remove.setForeground(Theme.RED);
                remove.setBorderPainted(false);
                remove.setContentAreaFilled(false);
                remove.setCursor(new Cursor(Cursor.HAND_CURSOR));
                remove.addActionListener(e -> {
                    cart.remove(idx);
                    refreshCartUI();
                    updatePricing();
                });

                row.add(info, BorderLayout.CENTER);
                row.add(remove, BorderLayout.EAST);
                cartListPanel.add(row);
            }
        }
        cartListPanel.revalidate();
        cartListPanel.repaint();
    }

    private void applyPromo() {
        appliedPromoCode = promoField.getText().trim().toUpperCase();
        updatePricing();
    }

    private PricingBreakdown computePricing(List<CartItem> items) {
        double baseSum = 0;
        double toppingsSum = 0;
        for (CartItem item : items) {
            baseSum += item.unitBasePrice * item.quantity;
            toppingsSum += item.unitToppingsPrice * item.quantity;
        }
        double subtotal = baseSum + toppingsSum;
        double discount = PizzaData.calculatePromoDiscount(appliedPromoCode, subtotal);
        double afterDiscount = Math.max(0.0, subtotal - discount);
        double gst = Math.round(afterDiscount * PizzaData.GST_RATE * 100.0) / 100.0;
        double total = Math.round((afterDiscount + gst) * 100.0) / 100.0;
        return new PricingBreakdown(baseSum, toppingsSum, subtotal, discount, gst, total);
    }

    private void updatePricing() {
        CartItem current = buildCurrentSelectionItem();
        itemPreviewLabel.setText(String.format("Current pizza: ₹%.2f", current.lineTotal()));

        List<CartItem> activeItems = cart.isEmpty() ? Collections.singletonList(current) : cart;
        PricingBreakdown p = computePricing(activeItems);

        subtotalValueLabel.setText(String.format("₹%.2f", p.baseSum));
        toppingsValueLabel.setText(String.format("₹%.2f", p.toppingsSum));
        discountValueLabel.setText(String.format("-₹%.2f", p.discount));
        gstValueLabel.setText(String.format("₹%.2f", p.gst));
        totalLabel.setText(String.format("₹%.2f", p.total));

        if (!appliedPromoCode.isEmpty()) {
            String msg = PizzaData.validatePromoMessage(appliedPromoCode, p.subtotal);
            promoFeedbackLabel.setText(msg);
            promoFeedbackLabel.setForeground(p.discount > 0 ? Theme.GREEN : Theme.RED);
        } else {
            promoFeedbackLabel.setText("Codes: SLICE10, WELCOME50, FEAST100");
            promoFeedbackLabel.setForeground(Theme.MUTED);
        }
    }

    private void onPhoneChanged() {
        String phone = phoneField.getText().trim();
        if (phone.length() < 10) {
            lookupBanner.setVisible(false);
            lastLookedUpPhone = "";
            return;
        }
        if (phone.equals(lastLookedUpPhone)) return;
        lastLookedUpPhone = phone;

        new SwingWorker<String[], Void>() {
            @Override
            protected String[] doInBackground() {
                String sql = "SELECT customer_name, delivery_address FROM pizza_customer_db.customer_orders " +
                             "WHERE phone=? ORDER BY created_at DESC LIMIT 1";
                try (Connection con = DB.getConnection(); PreparedStatement ps = con.prepareStatement(sql)) {
                    ps.setString(1, phone);
                    try (ResultSet rs = ps.executeQuery()) {
                        if (rs.next()) {
                            return new String[]{rs.getString(1), rs.getString(2)};
                        }
                    }
                } catch (Exception ignored) {
                }
                return null;
            }

            @Override
            protected void done() {
                try {
                    String[] result = get();
                    if (result != null && phone.equals(phoneField.getText().trim())) {
                        foundCustomerName = result[0];
                        foundCustomerAddress = result[1];
                        if (nameField.getText().trim().isEmpty() && addressField.getText().trim().isEmpty()) {
                            nameField.setText(foundCustomerName);
                            addressField.setText(foundCustomerAddress);
                            lookupBanner.setVisible(false);
                        } else {
                            lookupLabel.setText("Returning customer: " + foundCustomerName);
                            lookupBanner.setVisible(true);
                        }
                    } else {
                        lookupBanner.setVisible(false);
                    }
                } catch (Exception ignored) {
                }
            }
        }.execute();
    }

    private void placeOrder() {
        String customer = nameField.getText().trim();
        String phone = phoneField.getText().trim();
        String address = addressField.getText().trim();
        if (customer.isEmpty() || phone.isEmpty() || address.isEmpty()) {
            JOptionPane.showMessageDialog(this, "Please fill in your name, phone number and delivery address.",
                "Missing details", JOptionPane.WARNING_MESSAGE);
            return;
        }
        if (!phone.matches("[0-9]{10}")) {
            JOptionPane.showMessageDialog(this, "Enter a valid 10-digit phone number.",
                "Check phone number", JOptionPane.WARNING_MESSAGE);
            return;
        }

        final List<CartItem> orderItems = cart.isEmpty()
            ? Collections.singletonList(buildCurrentSelectionItem())
            : new ArrayList<>(cart);
        final PricingBreakdown pricing = computePricing(orderItems);
        final String promoToSave = pricing.discount > 0 ? appliedPromoCode : null;

        int totalQty = 0;
        StringBuilder descBuilder = new StringBuilder();
        for (int i = 0; i < orderItems.size(); i++) {
            CartItem it = orderItems.get(i);
            totalQty += it.quantity;
            if (i > 0) descBuilder.append(" | ");
            descBuilder.append(it.pizza).append(" (").append(it.size).append(", ").append(it.crust).append(") x").append(it.quantity);
        }
        final int finalTotalQty = totalQty;
        final String headlinePizza = orderItems.size() == 1
            ? orderItems.get(0).pizza
            : orderItems.get(0).pizza + " + " + (orderItems.size() - 1) + " more";
        final String fullDescription = descBuilder.length() > 255
            ? descBuilder.substring(0, 252) + "..."
            : descBuilder.toString();

        placeButton.setEnabled(false);
        placeButton.setText("Sending order...");

        new SwingWorker<Long, Void>() {
            private Exception failure;

            @Override
            protected Long doInBackground() {
                try (Connection con = DB.getConnection()) {
                    con.setAutoCommit(false);
                    try {
                        String customerSql = "INSERT INTO pizza_customer_db.customer_orders " +
                            "(customer_name, phone, delivery_address) VALUES (?,?,?)";
                        long orderId;
                        try (PreparedStatement ps = con.prepareStatement(customerSql, Statement.RETURN_GENERATED_KEYS)) {
                            ps.setString(1, customer);
                            ps.setString(2, phone);
                            ps.setString(3, address);
                            ps.executeUpdate();
                            try (ResultSet rs = ps.getGeneratedKeys()) {
                                rs.next();
                                orderId = rs.getLong(1);
                            }
                        }

                        String kitchenSql = "INSERT INTO pizza_kitchen_db.kitchen_orders " +
                            "(order_id, pizza_name, pizza_description, quantity, base_price, toppings_total, " +
                            "discount_amount, gst_amount, promo_code, total, status, accepted, declined) " +
                            "VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?)";
                        try (PreparedStatement ps = con.prepareStatement(kitchenSql)) {
                            ps.setLong(1, orderId);
                            ps.setString(2, headlinePizza);
                            ps.setString(3, fullDescription);
                            ps.setInt(4, finalTotalQty);
                            ps.setDouble(5, pricing.baseSum);
                            ps.setDouble(6, pricing.toppingsSum);
                            ps.setDouble(7, pricing.discount);
                            ps.setDouble(8, pricing.gst);
                            ps.setString(9, promoToSave);
                            ps.setDouble(10, pricing.total);
                            ps.setString(11, PizzaData.OrderStatus.PENDING.name());
                            ps.setBoolean(12, false);
                            ps.setBoolean(13, false);
                            ps.executeUpdate();
                        }

                        String itemSql = "INSERT INTO pizza_kitchen_db.kitchen_order_items " +
                            "(order_id, pizza_name, size_name, crust_name, quantity, unit_base_price, unit_toppings_price, line_total, toppings_summary) " +
                            "VALUES (?,?,?,?,?,?,?,?,?)";
                        String toppingSql = "INSERT INTO pizza_kitchen_db.kitchen_order_toppings " +
                            "(order_id, item_id, topping_name, topping_price) VALUES (?,?,?,?)";

                        try (PreparedStatement itemPs = con.prepareStatement(itemSql, Statement.RETURN_GENERATED_KEYS);
                             PreparedStatement topPs = con.prepareStatement(toppingSql)) {
                            for (CartItem item : orderItems) {
                                String topSummary = String.join(", ", item.toppings);
                                if (topSummary.length() > 255) topSummary = topSummary.substring(0, 252) + "...";
                                itemPs.setLong(1, orderId);
                                itemPs.setString(2, item.pizza);
                                itemPs.setString(3, item.size);
                                itemPs.setString(4, item.crust);
                                itemPs.setInt(5, item.quantity);
                                itemPs.setDouble(6, item.unitBasePrice);
                                itemPs.setDouble(7, item.unitToppingsPrice);
                                itemPs.setDouble(8, item.lineTotal());
                                itemPs.setString(9, topSummary);
                                itemPs.executeUpdate();

                                long itemId = 0;
                                try (ResultSet ik = itemPs.getGeneratedKeys()) {
                                    if (ik.next()) itemId = ik.getLong(1);
                                }

                                for (String topping : item.toppings) {
                                    topPs.setLong(1, orderId);
                                    topPs.setLong(2, itemId);
                                    topPs.setString(3, topping);
                                    topPs.setDouble(4, PizzaData.toppingPrice(topping));
                                    topPs.addBatch();
                                }
                            }
                            topPs.executeBatch();
                        }

                        con.commit();
                        return orderId;
                    } catch (Exception ex) {
                        con.rollback();
                        throw ex;
                    }
                } catch (Exception ex) {
                    failure = ex;
                    return null;
                }
            }

            @Override
            protected void done() {
                placeButton.setEnabled(true);
                placeButton.setText("Place order  →");
                if (failure != null) {
                    JOptionPane.showMessageDialog(CustomerOrderApp.this,
                        "Could not place order.\n" + failure.getMessage(),
                        "Database error", JOptionPane.ERROR_MESSAGE);
                    return;
                }
                try {
                    Long orderId = get();
                    cart.clear();
                    appliedPromoCode = "";
                    promoField.setText("");
                    nameField.setText("");
                    phoneField.setText("");
                    addressField.setText("");
                    lookupBanner.setVisible(false);
                    for (JCheckBox cb : toppingChecks) cb.setSelected(false);
                    quantityBox.setSelectedItem(1);
                    pizzaBox.setSelectedIndex(0);
                    sizeBox.setSelectedIndex(0);
                    crustBox.setSelectedIndex(0);
                    refreshCartUI();
                    updatePricing();

                    if (orderId != null) {
                        startTracking(orderId);
                        loadAndShowReceiptAsync(orderId, true);
                    }
                } catch (Exception ignored) {
                }
            }
        }.execute();
    }

    private void startTracking(long orderId) {
        trackedOrderId = orderId;
        trackIdField.setText(String.valueOf(orderId));
        viewBillButton.setEnabled(false);
        if (!trackTimer.isRunning()) trackTimer.start();
        pollTrackedOrder();
    }

    private void pollTrackedOrder() {
        final Long id = trackedOrderId;
        if (id == null) return;

        new SwingWorker<TrackedOrder, Void>() {
            @Override
            protected TrackedOrder doInBackground() {
                String sql = "SELECT order_id, pizza_name, pizza_description, quantity, total, status, accepted, declined, " +
                             "TIMESTAMPDIFF(SECOND, created_at, NOW()) AS elapsed_seconds " +
                             "FROM pizza_kitchen_db.kitchen_orders WHERE order_id=?";
                try (Connection con = DB.getConnection()) {
                    TrackedOrder t = null;
                    try (PreparedStatement ps = con.prepareStatement(sql)) {
                        ps.setLong(1, id);
                        try (ResultSet rs = ps.executeQuery()) {
                            if (rs.next()) {
                                t = new TrackedOrder();
                                t.id = rs.getLong("order_id");
                                t.pizza = rs.getString("pizza_name");
                                t.description = rs.getString("pizza_description");
                                t.quantity = rs.getInt("quantity");
                                t.total = rs.getDouble("total");
                                t.status = PizzaData.OrderStatus.fromRow(
                                    rs.getString("status"),
                                    rs.getBoolean("accepted"),
                                    rs.getBoolean("declined")
                                );
                                t.elapsedSeconds = Math.max(0, rs.getLong("elapsed_seconds"));
                            }
                        }
                    }
                    if (t != null) {
                        int[] queue = queryQueueAhead(con, id);
                        t.ordersAhead = queue[0];
                        t.pizzasAhead = queue[1];
                    }
                    return t;
                } catch (Exception ignored) {
                }
                return null;
            }

            @Override
            protected void done() {
                try {
                    TrackedOrder order = get();
                    if (order == null) {
                        trackHeadline.setText("Order #" + id + " not found");
                        trackSubline.setText("Check the Order ID and try again.");
                        trackEtaBanner.setVisible(false);
                        viewBillButton.setEnabled(false);
                        activeBanner.setVisible(false);
                        return;
                    }
                    renderTrackedOrder(order);
                    if (order.status.isTerminal()) {
                        trackTimer.stop();
                    }
                } catch (Exception ignored) {
                }
            }
        }.execute();
    }

    private void renderTrackedOrder(TrackedOrder order) {
        String elapsed = formatElapsedSeconds(order.elapsedSeconds);
        EtaInfo eta = computeEta(order.status, order.ordersAhead, order.pizzasAhead, order.quantity, order.elapsedSeconds);

        activeBanner.setVisible(true);
        String bannerEtaPart = order.status.isTerminal()
            ? eta.shortText
            : "ETA: " + eta.shortText;
        activeBannerText.setText(
            "Live Order #" + order.id + "  •  " + order.status.label().toUpperCase() +
            "  —  " + bannerEtaPart + " (" + elapsed + ")"
        );
        if (order.status == PizzaData.OrderStatus.DECLINED) {
            activeBanner.setBackground(Theme.RED_TINT);
        } else if (order.status == PizzaData.OrderStatus.READY || order.status == PizzaData.OrderStatus.COMPLETED) {
            activeBanner.setBackground(Theme.GREEN_TINT);
        } else {
            activeBanner.setBackground(Theme.ORANGE_TINT);
        }

        trackHeadline.setText("Order #" + order.id + "  •  " + order.status.label().toUpperCase());
        trackSubline.setText(order.status.customerMessage() + "  •  Placed " + elapsed);

        trackEtaBanner.setVisible(true);
        trackEtaLabel.setText(eta.bannerText);
        trackQueueLabel.setText(eta.queuePillText);
        if (order.status == PizzaData.OrderStatus.DECLINED) {
            trackEtaBanner.setBackground(Theme.RED_TINT);
            trackEtaBanner.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(Theme.RED),
                new EmptyBorder(10, 14, 10, 14)
            ));
            Theme.styleStatusPill(trackQueueLabel, Theme.RED, Color.WHITE);
        } else if (order.status == PizzaData.OrderStatus.READY || order.status == PizzaData.OrderStatus.COMPLETED) {
            trackEtaBanner.setBackground(Theme.GREEN_TINT);
            trackEtaBanner.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(Theme.GREEN),
                new EmptyBorder(10, 14, 10, 14)
            ));
            Theme.styleStatusPill(trackQueueLabel, Theme.GREEN, Color.WHITE);
        } else {
            trackEtaBanner.setBackground(Theme.ORANGE_TINT);
            trackEtaBanner.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(Theme.ORANGE),
                new EmptyBorder(10, 14, 10, 14)
            ));
            Theme.styleStatusPill(trackQueueLabel, Theme.NAVY, Color.WHITE);
        }

        String itemsSummary = (order.description != null && !order.description.isEmpty())
            ? order.description
            : (order.pizza + " × " + order.quantity);
        trackItemsLabel.setText("<html><b>Items:</b> " + escapeHtml(itemsSummary) + "</html>");
        trackTotalLabel.setText(String.format("Total: ₹%.2f", order.total));
        viewBillButton.setEnabled(true);

        boolean isDeclined = order.status == PizzaData.OrderStatus.DECLINED;
        declinedPill.setVisible(isDeclined);
        int activeIdx = order.status.ordinal();
        for (int i = 0; i < stepPills.size(); i++) {
            JLabel pill = stepPills.get(i);
            if (isDeclined) {
                Theme.styleStatusPill(pill, Theme.MUTED, Theme.BG);
            } else if (i < activeIdx) {
                Theme.styleStatusPill(pill, Theme.GREEN, Theme.GREEN_TINT);
            } else if (i == activeIdx) {
                Theme.styleStatusPill(pill, Color.WHITE, Theme.ORANGE_DARK);
            } else {
                Theme.styleStatusPill(pill, Theme.MUTED, Theme.BG);
            }
        }
    }

    private static int[] queryQueueAhead(Connection con, long orderId) {
        String sql = "SELECT COUNT(*) AS orders_ahead, COALESCE(SUM(quantity), 0) AS pizzas_ahead " +
                     "FROM pizza_kitchen_db.kitchen_orders " +
                     "WHERE order_id < ? AND status IN ('PENDING','ACCEPTED','PREPARING')";
        try (PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setLong(1, orderId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return new int[]{rs.getInt("orders_ahead"), rs.getInt("pizzas_ahead")};
                }
            }
        } catch (Exception ignored) {
        }
        return new int[]{0, 0};
    }

    private static EtaInfo computeEta(PizzaData.OrderStatus status, int ordersAhead, int pizzasAhead,
                                      int orderQty, long elapsedSeconds) {
        if (status == PizzaData.OrderStatus.DECLINED) {
            return new EtaInfo("Unavailable", "Estimated Arrival: Unavailable (Order Declined)", "Status: DECLINED");
        }
        if (status == PizzaData.OrderStatus.COMPLETED) {
            return new EtaInfo("Delivered", "Order Completed & Delivered", "Status: COMPLETED");
        }

        int prepMins = 8 + Math.min(10, Math.max(1, orderQty) * 2);
        int queueMins = ordersAhead * 4 + Math.min(8, pizzasAhead * 2);
        int deliveryMins = 10;
        int elapsedMins = (int) Math.max(0, elapsedSeconds / 60);

        int centerMins;
        String queuePill;
        if (status == PizzaData.OrderStatus.READY) {
            centerMins = Math.max(5, deliveryMins - Math.min(5, elapsedMins / 2));
            queuePill = "Status: READY • Out for Delivery";
        } else if (status == PizzaData.OrderStatus.PREPARING) {
            int remainingPrep = Math.max(3, prepMins - Math.min(prepMins - 3, elapsedMins / 2));
            centerMins = remainingPrep + deliveryMins;
            queuePill = "Status: PREPARING • In Oven";
        } else if (status == PizzaData.OrderStatus.ACCEPTED) {
            centerMins = (queueMins / 2) + prepMins + deliveryMins;
            queuePill = "Status: ACCEPTED • Queue #" + (ordersAhead + 1);
        } else {
            centerMins = queueMins + prepMins + deliveryMins;
            queuePill = "Status: PENDING • Queue #" + (ordersAhead + 1);
        }

        int minEta = Math.max(4, centerMins - 3);
        int maxEta = centerMins + 3;
        long arrivalMs = System.currentTimeMillis() + (centerMins * 60_000L);
        String arrivalClock = new SimpleDateFormat("h:mm a").format(new Date(arrivalMs));
        String shortText = minEta + "–" + maxEta + " mins (by " + arrivalClock + ")";
        String bannerText = "Estimated Arrival: " + shortText;
        return new EtaInfo(shortText, bannerText, queuePill);
    }

    private void loadAndShowReceiptAsync(final long orderId, final boolean openedRightAfterOrder) {
        new SwingWorker<OrderReceipt, Void>() {
            private Exception failure;

            @Override
            protected OrderReceipt doInBackground() {
                try (Connection con = DB.getConnection()) {
                    OrderReceipt receipt = new OrderReceipt();
                    receipt.orderId = orderId;

                    String custSql = "SELECT customer_name, phone, delivery_address, created_at " +
                                     "FROM pizza_customer_db.customer_orders WHERE order_id=?";
                    try (PreparedStatement ps = con.prepareStatement(custSql)) {
                        ps.setLong(1, orderId);
                        try (ResultSet rs = ps.executeQuery()) {
                            if (rs.next()) {
                                receipt.customerName = rs.getString("customer_name");
                                receipt.phone = rs.getString("phone");
                                receipt.address = rs.getString("delivery_address");
                                receipt.createdAt = rs.getTimestamp("created_at");
                            }
                        }
                    }

                    String kitchenSql = "SELECT pizza_name, pizza_description, quantity, base_price, toppings_total, " +
                                        "discount_amount, gst_amount, promo_code, total, status, accepted, declined, created_at, " +
                                        "TIMESTAMPDIFF(SECOND, created_at, NOW()) AS elapsed_seconds " +
                                        "FROM pizza_kitchen_db.kitchen_orders WHERE order_id=?";
                    try (PreparedStatement ps = con.prepareStatement(kitchenSql)) {
                        ps.setLong(1, orderId);
                        try (ResultSet rs = ps.executeQuery()) {
                            if (!rs.next()) {
                                return null;
                            }
                            receipt.headlinePizza = rs.getString("pizza_name");
                            receipt.description = rs.getString("pizza_description");
                            receipt.totalQuantity = rs.getInt("quantity");
                            receipt.baseSubtotal = rs.getDouble("base_price");
                            receipt.toppingsTotal = rs.getDouble("toppings_total");
                            receipt.discountAmount = rs.getDouble("discount_amount");
                            receipt.gstAmount = rs.getDouble("gst_amount");
                            receipt.promoCode = rs.getString("promo_code");
                            receipt.grandTotal = rs.getDouble("total");
                            receipt.status = PizzaData.OrderStatus.fromRow(
                                rs.getString("status"),
                                rs.getBoolean("accepted"),
                                rs.getBoolean("declined")
                            );
                            if (receipt.createdAt == null) {
                                receipt.createdAt = rs.getTimestamp("created_at");
                            }
                            receipt.elapsedSeconds = Math.max(0, rs.getLong("elapsed_seconds"));
                        }
                    }

                    String itemsSql = "SELECT pizza_name, size_name, crust_name, quantity, line_total, toppings_summary " +
                                      "FROM pizza_kitchen_db.kitchen_order_items WHERE order_id=? ORDER BY item_id ASC";
                    try (PreparedStatement ps = con.prepareStatement(itemsSql)) {
                        ps.setLong(1, orderId);
                        try (ResultSet rs = ps.executeQuery()) {
                            while (rs.next()) {
                                ReceiptItem item = new ReceiptItem();
                                item.pizza = rs.getString("pizza_name");
                                item.size = rs.getString("size_name");
                                item.crust = rs.getString("crust_name");
                                item.quantity = rs.getInt("quantity");
                                item.lineTotal = rs.getDouble("line_total");
                                item.toppingsSummary = rs.getString("toppings_summary");
                                receipt.items.add(item);
                            }
                        }
                    }

                    if (receipt.items.isEmpty()) {
                        ReceiptItem fallback = new ReceiptItem();
                        fallback.pizza = receipt.headlinePizza;
                        fallback.size = "Standard";
                        fallback.crust = "Hand-Tossed";
                        fallback.quantity = receipt.totalQuantity;
                        fallback.lineTotal = receipt.baseSubtotal + receipt.toppingsTotal;
                        fallback.toppingsSummary = receipt.description == null ? "" : receipt.description;
                        receipt.items.add(fallback);
                    }

                    int[] queue = queryQueueAhead(con, orderId);
                    receipt.ordersAhead = queue[0];
                    receipt.pizzasAhead = queue[1];
                    return receipt;
                } catch (Exception ex) {
                    failure = ex;
                    return null;
                }
            }

            @Override
            protected void done() {
                if (failure != null) {
                    JOptionPane.showMessageDialog(CustomerOrderApp.this,
                        "Order #" + orderId + " placed, but could not load bill receipt:\n" + failure.getMessage(),
                        "Receipt Error", JOptionPane.WARNING_MESSAGE);
                    return;
                }
                try {
                    OrderReceipt receipt = get();
                    if (receipt == null) {
                        JOptionPane.showMessageDialog(CustomerOrderApp.this,
                            "Receipt details not found for Order #" + orderId + ".",
                            "Receipt Not Found", JOptionPane.INFORMATION_MESSAGE);
                        return;
                    }
                    showBillDialog(receipt, openedRightAfterOrder);
                } catch (Exception ignored) {
                }
            }
        }.execute();
    }

    private void showBillDialog(final OrderReceipt receipt, boolean openedRightAfterOrder) {
        final EtaInfo eta = computeEta(
            receipt.status, receipt.ordersAhead, receipt.pizzasAhead, receipt.totalQuantity, receipt.elapsedSeconds
        );

        final JDialog dialog = new JDialog(this, "Slice & Serve | Order Receipt #" + receipt.orderId, true);
        dialog.setSize(700, 680);
        dialog.setMinimumSize(new Dimension(640, 560));
        dialog.setLocationRelativeTo(this);
        dialog.setLayout(new BorderLayout());
        dialog.getContentPane().setBackground(Theme.BG);

        JPanel header = new JPanel(new BorderLayout(12, 0));
        header.setBackground(Theme.NAVY);
        header.setBorder(new EmptyBorder(16, 24, 16, 24));
        JPanel brandCol = new JPanel(new GridLayout(2, 1, 0, 2));
        brandCol.setOpaque(false);
        JLabel brandTitle = new JLabel("SLICE & SERVE");
        brandTitle.setFont(Theme.font(19, true));
        brandTitle.setForeground(Color.WHITE);
        JLabel brandSub = new JLabel("Stone-baked pizzas  •  Tax Invoice & Order Summary");
        brandSub.setFont(Theme.font(11, false));
        brandSub.setForeground(new Color(196, 205, 222));
        brandCol.add(brandTitle);
        brandCol.add(brandSub);

        String pillText = receipt.status == PizzaData.OrderStatus.DECLINED
            ? "ORDER DECLINED"
            : (openedRightAfterOrder ? "ORDER CONFIRMED" : "STATUS: " + receipt.status.label().toUpperCase());
        JLabel statusPill = new JLabel(pillText);
        if (receipt.status == PizzaData.OrderStatus.DECLINED) {
            Theme.styleStatusPill(statusPill, Theme.RED, Theme.RED_TINT);
        } else {
            Theme.styleStatusPill(statusPill, Theme.GREEN, Theme.GREEN_TINT);
        }
        header.add(brandCol, BorderLayout.WEST);
        header.add(statusPill, BorderLayout.EAST);
        dialog.add(header, BorderLayout.NORTH);

        JPanel contentWrap = new JPanel(new BorderLayout());
        contentWrap.setOpaque(false);
        contentWrap.setBorder(new EmptyBorder(16, 20, 16, 20));

        JPanel card = new JPanel(new BorderLayout(0, 14));
        card.setBackground(Color.WHITE);
        card.setBorder(BorderFactory.createCompoundBorder(
            BorderFactory.createLineBorder(Theme.BORDER),
            new EmptyBorder(18, 20, 18, 20)
        ));

        JPanel topCardInfo = new JPanel(new BorderLayout(0, 14));
        topCardInfo.setOpaque(false);

        JPanel etaBanner = new JPanel(new BorderLayout(10, 0));
        if (receipt.status == PizzaData.OrderStatus.DECLINED) {
            etaBanner.setBackground(Theme.RED_TINT);
            etaBanner.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(Theme.RED),
                new EmptyBorder(10, 14, 10, 14)
            ));
        } else if (receipt.status == PizzaData.OrderStatus.READY || receipt.status == PizzaData.OrderStatus.COMPLETED) {
            etaBanner.setBackground(Theme.GREEN_TINT);
            etaBanner.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(Theme.GREEN),
                new EmptyBorder(10, 14, 10, 14)
            ));
        } else {
            etaBanner.setBackground(Theme.ORANGE_TINT);
            etaBanner.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(Theme.ORANGE),
                new EmptyBorder(10, 14, 10, 14)
            ));
        }
        JLabel etaLeft = new JLabel(eta.bannerText);
        etaLeft.setFont(Theme.font(13, true));
        etaLeft.setForeground(Theme.TEXT);
        JLabel etaRight = new JLabel(eta.queuePillText);
        Theme.styleStatusPill(etaRight, Theme.NAVY, Color.WHITE);
        etaBanner.add(etaLeft, BorderLayout.WEST);
        etaBanner.add(etaRight, BorderLayout.EAST);
        topCardInfo.add(etaBanner, BorderLayout.NORTH);

        String formattedDate = receipt.createdAt == null
            ? new SimpleDateFormat("dd MMM yyyy, hh:mm a").format(new Date())
            : new SimpleDateFormat("dd MMM yyyy, hh:mm a").format(receipt.createdAt);
        JPanel metaGrid = new JPanel(new GridLayout(2, 2, 16, 4));
        metaGrid.setOpaque(false);
        metaGrid.add(metaLabel("Order ID:", "#" + receipt.orderId));
        metaGrid.add(metaLabel("Customer:", nonEmpty(receipt.customerName, "Guest")
            + (nonEmpty(receipt.phone, "").isEmpty() ? "" : " (" + receipt.phone + ")")));
        metaGrid.add(metaLabel("Date:", formattedDate));
        metaGrid.add(metaLabel("Deliver to:", nonEmpty(receipt.address, "Counter Pickup")));
        topCardInfo.add(metaGrid, BorderLayout.SOUTH);
        card.add(topCardInfo, BorderLayout.NORTH);

        DefaultTableModel model = new DefaultTableModel(new Object[]{"Item", "Details", "Qty", "Amount"}, 0) {
            @Override public boolean isCellEditable(int row, int column) { return false; }
        };
        for (ReceiptItem item : receipt.items) {
            String details = nonEmpty(item.size, "Regular") + ", " + nonEmpty(item.crust, "Classic Hand-Tossed");
            if (item.toppingsSummary != null && !item.toppingsSummary.trim().isEmpty()) {
                details += "  •  " + item.toppingsSummary;
            }
            model.addRow(new Object[]{
                item.pizza,
                details,
                item.quantity,
                String.format("₹%.2f", item.lineTotal)
            });
        }

        JTable table = new JTable(model);
        table.setRowHeight(28);
        table.setFont(Theme.font(12, false));
        table.setForeground(Theme.TEXT);
        table.setGridColor(Theme.BORDER);
        table.setShowVerticalLines(false);
        table.setFillsViewportHeight(true);
        table.getTableHeader().setFont(Theme.font(12, true));
        table.getTableHeader().setBackground(Theme.BG);
        table.getTableHeader().setForeground(Theme.TEXT);
        table.getColumnModel().getColumn(0).setPreferredWidth(120);
        table.getColumnModel().getColumn(1).setPreferredWidth(280);
        table.getColumnModel().getColumn(2).setPreferredWidth(45);
        table.getColumnModel().getColumn(3).setPreferredWidth(85);

        DefaultTableCellRenderer centerRenderer = new DefaultTableCellRenderer();
        centerRenderer.setHorizontalAlignment(SwingConstants.CENTER);
        table.getColumnModel().getColumn(2).setCellRenderer(centerRenderer);
        DefaultTableCellRenderer rightRenderer = new DefaultTableCellRenderer();
        rightRenderer.setHorizontalAlignment(SwingConstants.RIGHT);
        table.getColumnModel().getColumn(3).setCellRenderer(rightRenderer);

        JScrollPane tableScroll = new JScrollPane(table);
        tableScroll.setBorder(BorderFactory.createLineBorder(Theme.BORDER));
        card.add(tableScroll, BorderLayout.CENTER);

        JPanel summaryWrap = new JPanel(new BorderLayout());
        summaryWrap.setOpaque(false);
        summaryWrap.setBorder(BorderFactory.createCompoundBorder(
            BorderFactory.createMatteBorder(1, 0, 0, 0, Theme.BORDER),
            new EmptyBorder(12, 0, 0, 0)
        ));

        JPanel summaryGrid = new JPanel(new GridLayout(0, 2, 18, 4));
        summaryGrid.setOpaque(false);
        summaryGrid.setPreferredSize(new Dimension(320, 115));
        addReceiptSummaryRow(summaryGrid, "Base & Crust Subtotal", String.format("₹%.2f", receipt.baseSubtotal), Theme.TEXT, false);
        addReceiptSummaryRow(summaryGrid, "Extra Toppings", String.format("₹%.2f", receipt.toppingsTotal), Theme.TEXT, false);
        if (receipt.discountAmount > 0) {
            String codePart = (receipt.promoCode != null && !receipt.promoCode.trim().isEmpty())
                ? " (" + receipt.promoCode.trim().toUpperCase() + ")"
                : "";
            addReceiptSummaryRow(summaryGrid, "Promo Discount" + codePart,
                String.format("-₹%.2f", receipt.discountAmount), Theme.GREEN, false);
        }
        addReceiptSummaryRow(summaryGrid, "GST (5%)", String.format("₹%.2f", receipt.gstAmount), Theme.MUTED, false);
        addReceiptSummaryRow(summaryGrid, "Grand Total", String.format("₹%.2f", receipt.grandTotal), Theme.ORANGE_DARK, true);
        summaryWrap.add(summaryGrid, BorderLayout.EAST);
        card.add(summaryWrap, BorderLayout.SOUTH);

        contentWrap.add(card, BorderLayout.CENTER);
        dialog.add(contentWrap, BorderLayout.CENTER);

        JPanel footer = new JPanel(new BorderLayout());
        footer.setOpaque(false);
        footer.setBorder(new EmptyBorder(0, 20, 16, 20));

        JButton saveBtn = new JButton("Save Receipt (.html)");
        Theme.styleSecondaryButton(saveBtn);
        saveBtn.addActionListener(e -> saveReceiptHtml(dialog, receipt, eta));

        JButton printBtn = new JButton("Print / Save PDF");
        Theme.styleSecondaryButton(printBtn);
        printBtn.addActionListener(e -> printReceipt(dialog, receipt, eta));

        JButton trackBtn = new JButton(openedRightAfterOrder ? "Track Order  →" : "Close");
        Theme.styleButton(trackBtn, Theme.ORANGE);
        trackBtn.addActionListener(e -> {
            dialog.dispose();
            if (openedRightAfterOrder) {
                tabs.setSelectedIndex(1);
            }
        });

        JPanel rightBtns = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        rightBtns.setOpaque(false);
        rightBtns.add(printBtn);
        rightBtns.add(trackBtn);

        footer.add(saveBtn, BorderLayout.WEST);
        footer.add(rightBtns, BorderLayout.EAST);
        dialog.add(footer, BorderLayout.SOUTH);

        dialog.setVisible(true);
    }

    private static JLabel metaLabel(String key, String value) {
        JLabel lbl = new JLabel("<html><span style='color:#737D8F'>" + escapeHtml(key) + "</span> <b>"
            + escapeHtml(value) + "</b></html>");
        lbl.setFont(Theme.font(12, false));
        lbl.setForeground(Theme.TEXT);
        return lbl;
    }

    private static void addReceiptSummaryRow(JPanel grid, String title, String value, Color color, boolean boldLarge) {
        JLabel left = new JLabel(title);
        left.setFont(Theme.font(boldLarge ? 14 : 12, boldLarge));
        left.setForeground(boldLarge ? Theme.ORANGE_DARK : Theme.MUTED);
        JLabel right = new JLabel(value, SwingConstants.RIGHT);
        right.setFont(Theme.font(boldLarge ? 16 : 12, true));
        right.setForeground(color);
        grid.add(left);
        grid.add(right);
    }

    private static void saveReceiptHtml(Component parent, OrderReceipt receipt, EtaInfo eta) {
        JFileChooser chooser = new JFileChooser();
        chooser.setSelectedFile(new File("slice_and_serve_bill_" + receipt.orderId + ".html"));
        chooser.setFileFilter(new FileNameExtensionFilter("HTML Receipt (*.html)", "html"));
        if (chooser.showSaveDialog(parent) != JFileChooser.APPROVE_OPTION) return;

        File file = chooser.getSelectedFile();
        if (!file.getName().toLowerCase().endsWith(".html")) {
            file = new File(file.getParentFile(), file.getName() + ".html");
        }
        try (BufferedWriter writer = new BufferedWriter(
                new OutputStreamWriter(new FileOutputStream(file), StandardCharsets.UTF_8))) {
            writer.write(buildReceiptHtml(receipt, eta));
            JOptionPane.showMessageDialog(parent, "Receipt saved to:\n" + file.getAbsolutePath(),
                "Receipt Saved", JOptionPane.INFORMATION_MESSAGE);
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(parent, "Could not save receipt:\n" + ex.getMessage(),
                "Save Error", JOptionPane.ERROR_MESSAGE);
        }
    }

    private static void printReceipt(Component parent, OrderReceipt receipt, EtaInfo eta) {
        try {
            JEditorPane pane = new JEditorPane("text/html", buildReceiptHtml(receipt, eta));
            pane.setEditable(false);
            pane.setSize(new Dimension(620, 800));
            pane.print();
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(parent, "Could not print receipt:\n" + ex.getMessage(),
                "Print Error", JOptionPane.ERROR_MESSAGE);
        }
    }

    private static String buildReceiptHtml(OrderReceipt receipt, EtaInfo eta) {
        String dateStr = receipt.createdAt == null
            ? new SimpleDateFormat("dd MMM yyyy, hh:mm a").format(new Date())
            : new SimpleDateFormat("dd MMM yyyy, hh:mm a").format(receipt.createdAt);

        StringBuilder rows = new StringBuilder();
        for (ReceiptItem it : receipt.items) {
            String details = nonEmpty(it.size, "Regular") + ", " + nonEmpty(it.crust, "Classic Hand-Tossed");
            if (it.toppingsSummary != null && !it.toppingsSummary.trim().isEmpty()) {
                details += " &bull; " + escapeHtml(it.toppingsSummary);
            }
            rows.append("<tr>")
                .append("<td style='padding:8px;border-bottom:1px solid #E5E9F0;'><b>").append(escapeHtml(it.pizza)).append("</b></td>")
                .append("<td style='padding:8px;border-bottom:1px solid #E5E9F0;color:#5A6578;'>").append(details).append("</td>")
                .append("<td style='padding:8px;border-bottom:1px solid #E5E9F0;text-align:center;'>").append(it.quantity).append("</td>")
                .append("<td style='padding:8px;border-bottom:1px solid #E5E9F0;text-align:right;'>₹").append(String.format("%.2f", it.lineTotal)).append("</td>")
                .append("</tr>");
        }

        String discountRow = "";
        if (receipt.discountAmount > 0) {
            String codePart = (receipt.promoCode != null && !receipt.promoCode.trim().isEmpty())
                ? " (" + escapeHtml(receipt.promoCode.trim().toUpperCase()) + ")"
                : "";
            discountRow = "<tr><td style='color:#279968;'>Promo Discount" + codePart + "</td>"
                + "<td style='text-align:right;color:#279968;'>-₹" + String.format("%.2f", receipt.discountAmount) + "</td></tr>";
        }

        return "<!DOCTYPE html><html><head><meta charset='UTF-8'><title>Order Receipt #" + receipt.orderId + "</title></head>"
            + "<body style='font-family:SansSerif,Arial,sans-serif;background:#F5F7FB;padding:24px;color:#262F3F;'>"
            + "<div style='max-width:640px;margin:0 auto;background:#FFFFFF;border:1px solid #E5E9F0;'>"
            + "<div style='background:#19233A;color:#FFFFFF;padding:18px 22px;'>"
            + "<div style='font-size:20px;font-weight:bold;'>SLICE &amp; SERVE</div>"
            + "<div style='font-size:12px;color:#C4CDDE;'>Stone-baked pizzas &bull; Tax Invoice &amp; Order Summary</div>"
            + "</div>"
            + "<div style='padding:18px 22px;'>"
            + "<div style='background:#FFF5EC;border:1px solid #F47D36;padding:10px 14px;margin-bottom:16px;font-weight:bold;'>"
            + escapeHtml(eta.bannerText) + " &nbsp;&bull;&nbsp; " + escapeHtml(eta.queuePillText)
            + "</div>"
            + "<table style='width:100%;font-size:12px;margin-bottom:16px;'>"
            + "<tr><td><span style='color:#737D8F;'>Order ID:</span> <b>#" + receipt.orderId + "</b></td>"
            + "<td><span style='color:#737D8F;'>Customer:</span> <b>" + escapeHtml(nonEmpty(receipt.customerName, "Guest"))
            + (nonEmpty(receipt.phone, "").isEmpty() ? "" : " (" + escapeHtml(receipt.phone) + ")") + "</b></td></tr>"
            + "<tr><td><span style='color:#737D8F;'>Date:</span> <b>" + escapeHtml(dateStr) + "</b></td>"
            + "<td><span style='color:#737D8F;'>Deliver to:</span> <b>" + escapeHtml(nonEmpty(receipt.address, "Counter Pickup")) + "</b></td></tr>"
            + "</table>"
            + "<table style='width:100%;border-collapse:collapse;font-size:12px;margin-bottom:16px;'>"
            + "<tr style='background:#F5F7FB;text-align:left;'>"
            + "<th style='padding:8px;border-bottom:1px solid #E5E9F0;'>Item</th>"
            + "<th style='padding:8px;border-bottom:1px solid #E5E9F0;'>Details</th>"
            + "<th style='padding:8px;border-bottom:1px solid #E5E9F0;text-align:center;'>Qty</th>"
            + "<th style='padding:8px;border-bottom:1px solid #E5E9F0;text-align:right;'>Amount</th>"
            + "</tr>" + rows + "</table>"
            + "<table style='width:280px;margin-left:auto;font-size:12px;'>"
            + "<tr><td style='color:#737D8F;'>Base &amp; Crust Subtotal</td><td style='text-align:right;'>₹" + String.format("%.2f", receipt.baseSubtotal) + "</td></tr>"
            + "<tr><td style='color:#737D8F;'>Extra Toppings</td><td style='text-align:right;'>₹" + String.format("%.2f", receipt.toppingsTotal) + "</td></tr>"
            + discountRow
            + "<tr><td style='color:#737D8F;'>GST (5%)</td><td style='text-align:right;'>₹" + String.format("%.2f", receipt.gstAmount) + "</td></tr>"
            + "<tr><td style='padding-top:8px;border-top:1px solid #E5E9F0;font-size:15px;font-weight:bold;color:#DE6322;'>Grand Total</td>"
            + "<td style='padding-top:8px;border-top:1px solid #E5E9F0;font-size:15px;font-weight:bold;color:#DE6322;text-align:right;'>₹"
            + String.format("%.2f", receipt.grandTotal) + "</td></tr>"
            + "</table></div></div></body></html>";
    }

    private static String nonEmpty(String value, String fallback) {
        return (value == null || value.trim().isEmpty()) ? fallback : value.trim();
    }

    private static String escapeHtml(String text) {
        if (text == null) return "";
        return text.replace("&", "&amp;")
                   .replace("<", "&lt;")
                   .replace(">", "&gt;")
                   .replace("\"", "&quot;")
                   .replace("'", "&#39;");
    }

    private static String formatElapsedSeconds(long totalSecs) {
        long secs = Math.max(0, totalSecs);
        long mins = secs / 60;
        long remSecs = secs % 60;
        if (mins >= 60) return (mins / 60) + "h " + (mins % 60) + "m ago";
        return mins + "m " + remSecs + "s ago";
    }

    @Override
    public void dispose() {
        if (trackTimer != null) trackTimer.stop();
        super.dispose();
    }

    private static class CartItem {
        final String pizza, size, crust;
        final int quantity;
        final double unitBasePrice, unitToppingsPrice;
        final List<String> toppings;

        CartItem(String pizza, String size, String crust, int quantity,
                 double unitBasePrice, double unitToppingsPrice, List<String> toppings) {
            this.pizza = pizza;
            this.size = size;
            this.crust = crust;
            this.quantity = quantity;
            this.unitBasePrice = unitBasePrice;
            this.unitToppingsPrice = unitToppingsPrice;
            this.toppings = toppings;
        }

        double lineTotal() {
            return (unitBasePrice + unitToppingsPrice) * quantity;
        }
    }

    private static class PricingBreakdown {
        final double baseSum, toppingsSum, subtotal, discount, gst, total;

        PricingBreakdown(double baseSum, double toppingsSum, double subtotal,
                         double discount, double gst, double total) {
            this.baseSum = baseSum;
            this.toppingsSum = toppingsSum;
            this.subtotal = subtotal;
            this.discount = discount;
            this.gst = gst;
            this.total = total;
        }
    }

    private static class TrackedOrder {
        long id;
        String pizza, description;
        int quantity;
        double total;
        PizzaData.OrderStatus status;
        long elapsedSeconds;
        int ordersAhead;
        int pizzasAhead;
    }

    private static class EtaInfo {
        final String shortText;
        final String bannerText;
        final String queuePillText;

        EtaInfo(String shortText, String bannerText, String queuePillText) {
            this.shortText = shortText;
            this.bannerText = bannerText;
            this.queuePillText = queuePillText;
        }
    }

    private static class ReceiptItem {
        String pizza, size, crust, toppingsSummary;
        int quantity;
        double lineTotal;
    }

    private static class OrderReceipt {
        long orderId;
        String customerName, phone, address;
        String headlinePizza, description, promoCode;
        int totalQuantity;
        double baseSubtotal, toppingsTotal, discountAmount, gstAmount, grandTotal;
        PizzaData.OrderStatus status = PizzaData.OrderStatus.PENDING;
        Timestamp createdAt;
        long elapsedSeconds;
        int ordersAhead;
        int pizzasAhead;
        final List<ReceiptItem> items = new ArrayList<>();
    }

    public static void main(String[] args) {
        try { UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName()); } catch (Exception ignored) {}
        SwingUtilities.invokeLater(() -> new CustomerOrderApp().setVisible(true));
    }
}
