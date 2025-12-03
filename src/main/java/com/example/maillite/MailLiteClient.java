package com.example.maillite;

import java.io.*;
import java.net.*;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.List;
import javax.swing.*;
import javax.swing.table.*;
import java.awt.*;
import java.awt.event.*;

public class MailLiteClient extends JFrame {
    private static final String SERVER_HOST = "localhost"; // Change to your server IP
    private static final int SERVER_PORT = 5000;
    private int udpPort = 0; // 0 = random available port

    private Socket socket;
    private BufferedReader in;
    private PrintWriter out;
    private DatagramSocket udpSocket;

    private String username;
    private long loginTime;
    private long lastLoginTime;
    private String currentStatus = "ACTIVE";
    private javax.swing.Timer idleTimer;
    private long lastActivityTime;

    // GUI Components
    private JTextField serverField, portField, usernameField;
    private JPasswordField passwordField;
    private JButton loginBtn, logoutBtn;
    private JPanel mainPanel, loginPanel;

    private DefaultTableModel inboxModel, sentModel, archiveModel, onlineModel;
    private JTable inboxTable, sentTable, archiveTable, onlineTable;
    private JTabbedPane folderTabs;

    private JTextArea messageBodyArea, composeBodyArea, logArea;
    private JTextField composeToField, composeSubjectField, searchField;
    private JLabel statusLabel;
    private JComboBox<String> statusCombo;

    private Map<String, Color> senderColors = new HashMap<>();
    private Random colorRandom = new Random(42);
    private List<MessageInfo> allMessages = new ArrayList<>();

    public MailLiteClient() {
        setupGUI();
        startIdleTimer();
    }

    private void setupGUI() {
        setTitle("MailLite Client");
        setSize(1200, 800);
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setLayout(new BorderLayout());

        // Set modern look and feel
        try {
            UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
        } catch (Exception e) {
            // Use default if system look fails
        }

        // Login Panel
        loginPanel = createLoginPanel();

        // Main Panel (hidden initially)
        mainPanel = createMainPanel();
        mainPanel.setVisible(false);

        add(loginPanel, BorderLayout.CENTER);

        setVisible(true);
    }

    private JPanel createLoginPanel() {
        JPanel panel = new JPanel(new GridBagLayout());
        panel.setBackground(new Color(245, 247, 250));
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(8, 8, 8, 8);
        gbc.fill = GridBagConstraints.HORIZONTAL;

        // Title with icon
        JLabel titleLabel = new JLabel("📧 MailLite");
        titleLabel.setFont(new Font("Segoe UI", Font.BOLD, 32));
        titleLabel.setForeground(new Color(41, 98, 255));
        gbc.gridx = 0; gbc.gridy = 0; gbc.gridwidth = 2;
        panel.add(titleLabel, gbc);

        JLabel subtitleLabel = new JLabel("Secure Email Communication");
        subtitleLabel.setFont(new Font("Segoe UI", Font.PLAIN, 14));
        subtitleLabel.setForeground(new Color(100, 100, 100));
        gbc.gridy = 1;
        panel.add(subtitleLabel, gbc);

        // Add spacing
        gbc.gridy = 2;
        panel.add(Box.createVerticalStrut(20), gbc);

        gbc.gridwidth = 1;
        gbc.gridy = 3;
        JLabel serverLabel = new JLabel("Server:");
        serverLabel.setFont(new Font("Segoe UI", Font.PLAIN, 14));
        panel.add(serverLabel, gbc);
        gbc.gridx = 1;
        serverField = new JTextField(SERVER_HOST, 20);
        serverField.setFont(new Font("Segoe UI", Font.PLAIN, 14));
        serverField.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(200, 200, 200), 1),
                BorderFactory.createEmptyBorder(5, 8, 5, 8)));
        panel.add(serverField, gbc);

        gbc.gridx = 0; gbc.gridy = 4;
        JLabel portLabel = new JLabel("Port:");
        portLabel.setFont(new Font("Segoe UI", Font.PLAIN, 14));
        panel.add(portLabel, gbc);
        gbc.gridx = 1;
        portField = new JTextField(String.valueOf(SERVER_PORT), 20);
        portField.setFont(new Font("Segoe UI", Font.PLAIN, 14));
        portField.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(200, 200, 200), 1),
                BorderFactory.createEmptyBorder(5, 8, 5, 8)));
        panel.add(portField, gbc);

        gbc.gridx = 0; gbc.gridy = 5;
        JLabel usernameLabel = new JLabel("Username:");
        usernameLabel.setFont(new Font("Segoe UI", Font.PLAIN, 14));
        panel.add(usernameLabel, gbc);
        gbc.gridx = 1;
        usernameField = new JTextField(20);
        usernameField.setFont(new Font("Segoe UI", Font.PLAIN, 14));
        usernameField.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(200, 200, 200), 1),
                BorderFactory.createEmptyBorder(5, 8, 5, 8)));
        panel.add(usernameField, gbc);

        gbc.gridx = 0; gbc.gridy = 6;
        JLabel passwordLabel = new JLabel("Password:");
        passwordLabel.setFont(new Font("Segoe UI", Font.PLAIN, 14));
        panel.add(passwordLabel, gbc);
        gbc.gridx = 1;
        passwordField = new JPasswordField(20);
        passwordField.setFont(new Font("Segoe UI", Font.PLAIN, 14));
        passwordField.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(200, 200, 200), 1),
                BorderFactory.createEmptyBorder(5, 8, 5, 8)));
        panel.add(passwordField, gbc);

        gbc.gridx = 0; gbc.gridy = 7; gbc.gridwidth = 2;
        gbc.insets = new Insets(20, 8, 8, 8);
        loginBtn = new JButton("Login");
        loginBtn.setFont(new Font("Segoe UI", Font.BOLD, 16));
        loginBtn.setBackground(new Color(41, 98, 255));
        loginBtn.setForeground(Color.WHITE);
        loginBtn.setFocusPainted(false);
        loginBtn.setBorderPainted(false);
        loginBtn.setPreferredSize(new Dimension(200, 40));
        loginBtn.setCursor(new Cursor(Cursor.HAND_CURSOR));
        loginBtn.addActionListener(e -> login());
        panel.add(loginBtn, gbc);

        // Add enter key support
        ActionListener loginAction = e -> login();
        usernameField.addActionListener(loginAction);
        passwordField.addActionListener(loginAction);

        return panel;
    }

    private JPanel createMainPanel() {
        JPanel panel = new JPanel(new BorderLayout());

        // Left panel - Folders and Online Users
        JPanel leftPanel = new JPanel(new BorderLayout());
        leftPanel.setPreferredSize(new Dimension(250, 0));

        // Status selector
        JPanel statusPanel = new JPanel(new FlowLayout(FlowLayout.LEFT));
        statusPanel.add(new JLabel("Status:"));
        statusCombo = new JComboBox<>(new String[]{"ACTIVE", "BUSY", "AWAY"});
        statusCombo.addActionListener(e -> changeStatus());
        statusPanel.add(statusCombo);
        leftPanel.add(statusPanel, BorderLayout.NORTH);

        // Online users
        JPanel onlinePanel = new JPanel(new BorderLayout());
        onlinePanel.setBorder(BorderFactory.createTitledBorder("Online Users"));
        String[] onlineCols = {"User", "Status"};
        onlineModel = new DefaultTableModel(onlineCols, 0) {
            public boolean isCellEditable(int row, int col) { return false; }
        };
        onlineTable = new JTable(onlineModel);
        onlineTable.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        JScrollPane onlineScroll = new JScrollPane(onlineTable);
        onlinePanel.add(onlineScroll, BorderLayout.CENTER);

        JButton refreshOnlineBtn = new JButton("Refresh");
        refreshOnlineBtn.addActionListener(e -> refreshOnlineUsers());
        onlinePanel.add(refreshOnlineBtn, BorderLayout.SOUTH);

        leftPanel.add(onlinePanel, BorderLayout.CENTER);

        // Logout button
        logoutBtn = new JButton("Logout");
        logoutBtn.addActionListener(e -> logout());
        leftPanel.add(logoutBtn, BorderLayout.SOUTH);

        panel.add(leftPanel, BorderLayout.WEST);

        // Center panel - Message folders
        JPanel centerPanel = new JPanel(new BorderLayout());
        centerPanel.setBackground(Color.WHITE);
        centerPanel.setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));

        // Search panel
        JPanel searchPanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 10));
        searchPanel.setBackground(Color.WHITE);
        JLabel searchLabel = new JLabel("🔍");
        searchLabel.setFont(new Font("Segoe UI", Font.PLAIN, 16));
        searchPanel.add(searchLabel);
        searchField = new JTextField(20);
        searchField.setFont(new Font("Segoe UI", Font.PLAIN, 13));
        searchField.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(200, 200, 200), 1),
                BorderFactory.createEmptyBorder(5, 8, 5, 8)));
        searchField.addActionListener(e -> performSearch());
        searchPanel.add(searchField);

        JButton searchBtn = new JButton("Search");
        searchBtn.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        searchBtn.setBackground(new Color(41, 98, 255));
        searchBtn.setForeground(Color.WHITE);
        searchBtn.setFocusPainted(false);
        searchBtn.setBorderPainted(false);
        searchBtn.setCursor(new Cursor(Cursor.HAND_CURSOR));
        searchBtn.addActionListener(e -> performSearch());
        searchPanel.add(searchBtn);

        JButton clearBtn = new JButton("Clear");
        clearBtn.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        clearBtn.setBackground(new Color(108, 117, 125));
        clearBtn.setForeground(Color.WHITE);
        clearBtn.setFocusPainted(false);
        clearBtn.setBorderPainted(false);
        clearBtn.setCursor(new Cursor(Cursor.HAND_CURSOR));
        clearBtn.addActionListener(e -> {
            searchField.setText("");
            refreshCurrentFolder();
        });
        searchPanel.add(clearBtn);
        centerPanel.add(searchPanel, BorderLayout.NORTH);

        // Folder tabs
        folderTabs = new JTabbedPane();
        folderTabs.setFont(new Font("Segoe UI", Font.BOLD, 13));
        folderTabs.setBackground(Color.WHITE);

        // Inbox
        String[] cols = {"ID", "From", "Subject", "Date", "Size"};
        inboxModel = new DefaultTableModel(cols, 0) {
            public boolean isCellEditable(int row, int col) { return false; }
        };
        inboxTable = new JTable(inboxModel);
        setupMessageTable(inboxTable);
        JScrollPane inboxScroll = new JScrollPane(inboxTable);
        inboxScroll.setBorder(BorderFactory.createLineBorder(new Color(220, 220, 220), 1));
        JPanel inboxPanel = createFolderPanel(inboxScroll, inboxTable, "inbox");
        folderTabs.addTab("📥 Inbox", inboxPanel);

        // Sent
        sentModel = new DefaultTableModel(cols, 0) {
            public boolean isCellEditable(int row, int col) { return false; }
        };
        sentTable = new JTable(sentModel);
        setupMessageTable(sentTable);
        JScrollPane sentScroll = new JScrollPane(sentTable);
        sentScroll.setBorder(BorderFactory.createLineBorder(new Color(220, 220, 220), 1));
        JPanel sentPanel = createFolderPanel(sentScroll, sentTable, "sent");
        folderTabs.addTab("📤 Sent", sentPanel);

        // Archive
        archiveModel = new DefaultTableModel(cols, 0) {
            public boolean isCellEditable(int row, int col) { return false; }
        };
        archiveTable = new JTable(archiveModel);
        setupMessageTable(archiveTable);
        JScrollPane archiveScroll = new JScrollPane(archiveTable);
        archiveScroll.setBorder(BorderFactory.createLineBorder(new Color(220, 220, 220), 1));
        JPanel archivePanel = createFolderPanel(archiveScroll, archiveTable, "archive");
        folderTabs.addTab("📦 Archive", archivePanel);

        folderTabs.addChangeListener(e -> refreshCurrentFolder());

        // Message reading pane
        JPanel readPanel = new JPanel(new BorderLayout());
        readPanel.setBackground(Color.WHITE);
        readPanel.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(220, 220, 220), 1),
                BorderFactory.createEmptyBorder(10, 10, 10, 10)));

        JLabel readTitle = new JLabel("📧 Message Content");
        readTitle.setFont(new Font("Segoe UI", Font.BOLD, 14));
        readTitle.setBorder(BorderFactory.createEmptyBorder(0, 0, 10, 0));
        readPanel.add(readTitle, BorderLayout.NORTH);

        messageBodyArea = new JTextArea();
        messageBodyArea.setEditable(false);
        messageBodyArea.setLineWrap(true);
        messageBodyArea.setWrapStyleWord(true);
        messageBodyArea.setFont(new Font("Segoe UI", Font.PLAIN, 13));
        messageBodyArea.setBackground(new Color(250, 250, 250));
        JScrollPane msgScroll = new JScrollPane(messageBodyArea);
        msgScroll.setBorder(null);
        readPanel.add(msgScroll, BorderLayout.CENTER);

        JSplitPane centerSplit = new JSplitPane(JSplitPane.VERTICAL_SPLIT, folderTabs, readPanel);
        centerSplit.setDividerLocation(300);
        centerSplit.setBorder(null);
        centerPanel.add(centerSplit, BorderLayout.CENTER);

        panel.add(centerPanel, BorderLayout.CENTER);

        // Right panel - Compose
        JPanel rightPanel = new JPanel(new BorderLayout());
        rightPanel.setPreferredSize(new Dimension(350, 0));
        rightPanel.setBackground(new Color(248, 249, 250));
        rightPanel.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 1, 0, 0, new Color(220, 220, 220)),
                BorderFactory.createEmptyBorder(10, 10, 10, 10)));

        JLabel composeTitle = new JLabel("✉️ Compose Message");
        composeTitle.setFont(new Font("Segoe UI", Font.BOLD, 16));
        composeTitle.setBorder(BorderFactory.createEmptyBorder(0, 0, 15, 0));
        rightPanel.add(composeTitle, BorderLayout.NORTH);

        JPanel composeFields = new JPanel(new GridBagLayout());
        composeFields.setBackground(new Color(248, 249, 250));
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.fill = GridBagConstraints.HORIZONTAL;
        gbc.insets = new Insets(5, 5, 5, 5);

        gbc.gridx = 0; gbc.gridy = 0;
        gbc.weightx = 0;
        JLabel toLabel = new JLabel("To:");
        toLabel.setFont(new Font("Segoe UI", Font.BOLD, 13));
        composeFields.add(toLabel, gbc);
        gbc.gridx = 1;
        gbc.weightx = 1;
        composeToField = new JTextField();
        composeToField.setFont(new Font("Segoe UI", Font.PLAIN, 13));
        composeToField.setPreferredSize(new Dimension(250, 30));
        composeToField.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(200, 200, 200), 1),
                BorderFactory.createEmptyBorder(5, 8, 5, 8)));
        composeFields.add(composeToField, gbc);

        gbc.gridx = 0; gbc.gridy = 1;
        gbc.weightx = 0;
        JLabel subjLabel = new JLabel("Subject:");
        subjLabel.setFont(new Font("Segoe UI", Font.BOLD, 13));
        composeFields.add(subjLabel, gbc);
        gbc.gridx = 1;
        gbc.weightx = 1;
        composeSubjectField = new JTextField();
        composeSubjectField.setFont(new Font("Segoe UI", Font.PLAIN, 13));
        composeSubjectField.setPreferredSize(new Dimension(250, 30));
        composeSubjectField.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(200, 200, 200), 1),
                BorderFactory.createEmptyBorder(5, 8, 5, 8)));
        composeFields.add(composeSubjectField, gbc);

        JPanel fieldsWrapper = new JPanel(new BorderLayout());
        fieldsWrapper.setBackground(new Color(248, 249, 250));
        fieldsWrapper.add(composeFields, BorderLayout.NORTH);
        rightPanel.add(fieldsWrapper, BorderLayout.NORTH);

        JPanel bodyPanel = new JPanel(new BorderLayout());
        bodyPanel.setBackground(new Color(248, 249, 250));
        bodyPanel.setBorder(BorderFactory.createEmptyBorder(10, 0, 0, 0));

        JLabel bodyLabel = new JLabel("Message:");
        bodyLabel.setFont(new Font("Segoe UI", Font.BOLD, 13));
        bodyLabel.setBorder(BorderFactory.createEmptyBorder(0, 0, 5, 0));
        bodyPanel.add(bodyLabel, BorderLayout.NORTH);

        composeBodyArea = new JTextArea();
        composeBodyArea.setLineWrap(true);
        composeBodyArea.setWrapStyleWord(true);
        composeBodyArea.setFont(new Font("Segoe UI", Font.PLAIN, 13));
        composeBodyArea.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(200, 200, 200), 1),
                BorderFactory.createEmptyBorder(8, 8, 8, 8)));
        JScrollPane composeScroll = new JScrollPane(composeBodyArea);
        composeScroll.setBorder(null);
        bodyPanel.add(composeScroll, BorderLayout.CENTER);
        rightPanel.add(bodyPanel, BorderLayout.CENTER);

        JPanel composeButtons = new JPanel(new FlowLayout(FlowLayout.CENTER, 10, 10));
        composeButtons.setBackground(new Color(248, 249, 250));

        JButton sendBtn = new JButton("📤 Send");
        sendBtn.setFont(new Font("Segoe UI", Font.BOLD, 13));
        sendBtn.setBackground(new Color(40, 167, 69));
        sendBtn.setForeground(Color.WHITE);
        sendBtn.setFocusPainted(false);
        sendBtn.setBorderPainted(false);
        sendBtn.setPreferredSize(new Dimension(120, 35));
        sendBtn.setCursor(new Cursor(Cursor.HAND_CURSOR));
        sendBtn.addActionListener(e -> sendMessage());
        composeButtons.add(sendBtn);

        JButton clearComposeBtn = new JButton("🗑️ Clear");
        clearComposeBtn.setFont(new Font("Segoe UI", Font.PLAIN, 13));
        clearComposeBtn.setBackground(new Color(108, 117, 125));
        clearComposeBtn.setForeground(Color.WHITE);
        clearComposeBtn.setFocusPainted(false);
        clearComposeBtn.setBorderPainted(false);
        clearComposeBtn.setPreferredSize(new Dimension(120, 35));
        clearComposeBtn.setCursor(new Cursor(Cursor.HAND_CURSOR));
        clearComposeBtn.addActionListener(e -> clearCompose());
        composeButtons.add(clearComposeBtn);
        rightPanel.add(composeButtons, BorderLayout.SOUTH);

        panel.add(rightPanel, BorderLayout.EAST);

        // Status bar
        statusLabel = new JLabel(" Not connected");
        statusLabel.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        statusLabel.setBackground(new Color(248, 249, 250));
        statusLabel.setOpaque(true);
        statusLabel.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(1, 0, 0, 0, new Color(220, 220, 220)),
                BorderFactory.createEmptyBorder(8, 10, 8, 10)));
        panel.add(statusLabel, BorderLayout.SOUTH);

        // Logs (bottom)
        JPanel logPanel = new JPanel(new BorderLayout());
        logPanel.setBackground(Color.WHITE);
        logPanel.setBorder(BorderFactory.createEmptyBorder(5, 10, 5, 10));
        logPanel.setPreferredSize(new Dimension(0, 150));

        JLabel logTitle = new JLabel("📋 Activity Log");
        logTitle.setFont(new Font("Segoe UI", Font.BOLD, 13));
        logTitle.setBorder(BorderFactory.createEmptyBorder(5, 0, 5, 0));
        logPanel.add(logTitle, BorderLayout.NORTH);

        logArea = new JTextArea();
        logArea.setEditable(false);
        logArea.setFont(new Font("Consolas", Font.PLAIN, 11));
        logArea.setBackground(new Color(250, 250, 250));
        JScrollPane logScroll = new JScrollPane(logArea);
        logScroll.setBorder(BorderFactory.createLineBorder(new Color(220, 220, 220), 1));
        logPanel.add(logScroll, BorderLayout.CENTER);

        JButton exportLogBtn = new JButton("💾 Export Log");
        exportLogBtn.setFont(new Font("Segoe UI", Font.PLAIN, 11));
        exportLogBtn.setBackground(new Color(240, 240, 240));
        exportLogBtn.setFocusPainted(false);
        exportLogBtn.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(200, 200, 200), 1),
                BorderFactory.createEmptyBorder(5, 10, 5, 10)));
        exportLogBtn.setCursor(new Cursor(Cursor.HAND_CURSOR));
        exportLogBtn.addActionListener(e -> exportLog());
        JPanel exportPanel = new JPanel(new FlowLayout(FlowLayout.CENTER));
        exportPanel.setBackground(Color.WHITE);
        exportPanel.add(exportLogBtn);
        logPanel.add(exportPanel, BorderLayout.SOUTH);

        JSplitPane mainSplit = new JSplitPane(JSplitPane.VERTICAL_SPLIT, panel, logPanel);
        mainSplit.setDividerLocation(600);
        mainSplit.setBorder(null);

        JPanel wrapper = new JPanel(new BorderLayout());
        wrapper.add(mainSplit, BorderLayout.CENTER);

        return wrapper;
    }

    private JPanel createFolderPanel(JScrollPane scroll, JTable table, String folder) {
        JPanel panel = new JPanel(new BorderLayout());
        panel.setBackground(Color.WHITE);
        panel.add(scroll, BorderLayout.CENTER);

        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.CENTER, 10, 10));
        buttons.setBackground(Color.WHITE);

        JButton refreshBtn = new JButton("🔄 Refresh");
        refreshBtn.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        refreshBtn.setBackground(new Color(240, 240, 240));
        refreshBtn.setFocusPainted(false);
        refreshBtn.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(200, 200, 200), 1),
                BorderFactory.createEmptyBorder(5, 12, 5, 12)));
        refreshBtn.setCursor(new Cursor(Cursor.HAND_CURSOR));
        refreshBtn.addActionListener(e -> refreshCurrentFolder());
        buttons.add(refreshBtn);

        if (folder.equals("inbox")) {
            JButton archiveBtn = new JButton("📦 Archive");
            archiveBtn.setFont(new Font("Segoe UI", Font.PLAIN, 12));
            archiveBtn.setBackground(new Color(255, 193, 7));
            archiveBtn.setForeground(Color.WHITE);
            archiveBtn.setFocusPainted(false);
            archiveBtn.setBorderPainted(false);
            archiveBtn.setCursor(new Cursor(Cursor.HAND_CURSOR));
            archiveBtn.addActionListener(e -> archiveSelected());
            buttons.add(archiveBtn);

            JButton exportBtn = new JButton("💾 Export");
            exportBtn.setFont(new Font("Segoe UI", Font.PLAIN, 12));
            exportBtn.setBackground(new Color(23, 162, 184));
            exportBtn.setForeground(Color.WHITE);
            exportBtn.setFocusPainted(false);
            exportBtn.setBorderPainted(false);
            exportBtn.setCursor(new Cursor(Cursor.HAND_CURSOR));
            exportBtn.addActionListener(e -> exportHistory());
            buttons.add(exportBtn);
        } else if (folder.equals("archive")) {
            JButton restoreBtn = new JButton("↩️ Restore");
            restoreBtn.setFont(new Font("Segoe UI", Font.PLAIN, 12));
            restoreBtn.setBackground(new Color(40, 167, 69));
            restoreBtn.setForeground(Color.WHITE);
            restoreBtn.setFocusPainted(false);
            restoreBtn.setBorderPainted(false);
            restoreBtn.setCursor(new Cursor(Cursor.HAND_CURSOR));
            restoreBtn.addActionListener(e -> restoreSelected());
            buttons.add(restoreBtn);
        }

        panel.add(buttons, BorderLayout.SOUTH);
        return panel;
    }

    private void setupMessageTable(JTable table) {
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        table.setRowHeight(32);
        table.setShowGrid(false);
        table.setIntercellSpacing(new Dimension(0, 1));
        table.getTableHeader().setFont(new Font("Segoe UI", Font.BOLD, 12));
        table.getTableHeader().setBackground(new Color(230, 232, 235));
        table.getTableHeader().setForeground(new Color(50, 50, 50));

        table.addMouseListener(new MouseAdapter() {
            public void mouseClicked(MouseEvent e) {
                if (e.getClickCount() == 2) {
                    viewMessage();
                }
            }
        });

        table.setDefaultRenderer(Object.class, new DefaultTableCellRenderer() {
            public Component getTableCellRendererComponent(JTable table, Object value,
                                                           boolean isSelected, boolean hasFocus, int row, int column) {
                Component c = super.getTableCellRendererComponent(table, value, isSelected, hasFocus, row, column);

                if (isSelected) {
                    c.setBackground(new Color(184, 207, 229));
                    c.setForeground(Color.BLACK);
                } else {
                    if (column == 1) { // From column
                        String from = (String) table.getValueAt(row, 1);
                        c.setBackground(getSenderColor(from));
                        c.setForeground(Color.BLACK);
                    } else {
                        c.setBackground(Color.WHITE);
                        c.setForeground(Color.BLACK);
                    }
                }

                if (c instanceof JLabel) {
                    ((JLabel) c).setBorder(BorderFactory.createEmptyBorder(5, 8, 5, 8));
                }

                return c;
            }
        });
    }

    private Color getSenderColor(String sender) {
        return senderColors.computeIfAbsent(sender, s -> {
            float hue = colorRandom.nextFloat();
            return Color.getHSBColor(hue, 0.3f, 1.0f);
        });
    }

    private void startIdleTimer() {
        lastActivityTime = System.currentTimeMillis();

        // Monitor keyboard activity - throttled
        KeyboardFocusManager.getCurrentKeyboardFocusManager().addKeyEventDispatcher(e -> {
            if (e.getID() == KeyEvent.KEY_PRESSED) {
                resetIdleTimer();
            }
            return false;
        });

        // Monitor mouse movement with a global listener
        Toolkit.getDefaultToolkit().addAWTEventListener(event -> {
            if (event instanceof MouseEvent) {
                MouseEvent mouseEvent = (MouseEvent) event;
                if (mouseEvent.getID() == MouseEvent.MOUSE_MOVED ||
                        mouseEvent.getID() == MouseEvent.MOUSE_CLICKED ||
                        mouseEvent.getID() == MouseEvent.MOUSE_PRESSED) {
                    resetIdleTimer();
                }
            }
        }, AWTEvent.MOUSE_EVENT_MASK | AWTEvent.MOUSE_MOTION_EVENT_MASK);

        // Check idle every 5 seconds
        idleTimer = new javax.swing.Timer(5000, e -> checkIdle());
        idleTimer.start();
    }

    private void resetIdleTimer() {
        long now = System.currentTimeMillis();
        // Only update if it's been at least 1 second since last update (throttle)
        if (now - lastActivityTime > 1000) {
            lastActivityTime = now;

            // If coming back from AWAY, change to ACTIVE
            if (socket != null && !socket.isClosed() && currentStatus.equals("AWAY")) {
                currentStatus = "ACTIVE";
                SwingUtilities.invokeLater(() -> statusCombo.setSelectedItem("ACTIVE"));
                sendCommand("SETSTAT ACTIVE");
                log("Status changed to ACTIVE (activity detected)");
                new Thread(() -> refreshOnlineUsers()).start();
            }
        }
    }

    private void checkIdle() {
        if (socket != null && !socket.isClosed()) {
            long idleMillis = System.currentTimeMillis() - lastActivityTime;
            long idleSeconds = idleMillis / 1000;

            // Change to AWAY after 60 seconds (1 minute) of inactivity
            if (idleSeconds >= 60 && !currentStatus.equals("AWAY")) {
                currentStatus = "AWAY";
                SwingUtilities.invokeLater(() -> statusCombo.setSelectedItem("AWAY"));
                sendCommand("SETSTAT AWAY");
                log("Auto-away after 60s idle");
                new Thread(() -> refreshOnlineUsers()).start();
            }
        }
    }

    private void login() {
        String host = serverField.getText().trim();
        int port = Integer.parseInt(portField.getText().trim());
        username = usernameField.getText().trim();
        String password = new String(passwordField.getPassword());

        try {
            socket = new Socket(host, port);
            in = new BufferedReader(new InputStreamReader(socket.getInputStream()));
            out = new PrintWriter(socket.getOutputStream(), true);

            // Start UDP listener
            udpSocket = new DatagramSocket(0); // 0 = bind to any available port
            udpPort = udpSocket.getLocalPort(); // Get the actual port assigned
            startUdpListener();

            // HELO
            sendCommand("HELO " + username + " UDP:" + udpPort);
            String response = in.readLine();

            if (!response.startsWith("250")) {
                throw new Exception("HELO failed: " + response);
            }

            // AUTH
            sendCommand("AUTH " + username + " " + password);
            response = in.readLine();

            if (response.startsWith("235")) {
                String[] parts = response.split(" ");
                if (parts.length > 2) {
                    lastLoginTime = Long.parseLong(parts[2]);
                }

                loginTime = System.currentTimeMillis();
                log("Login successful: " + username);

                // Switch to main panel
                remove(loginPanel);
                add(mainPanel, BorderLayout.CENTER);
                mainPanel.setVisible(true);
                revalidate();
                repaint();

                updateStatus();

                // Refresh in background thread to prevent GUI freeze
                new Thread(() -> {
                    try {
                        Thread.sleep(500); // Small delay
                        refreshAll();
                    } catch (Exception e) {
                        log("Error during initial refresh: " + e.getMessage());
                    }
                }).start();

                startStatusUpdateTimer();

            } else {
                throw new Exception("Authentication failed");
            }

        } catch (Exception e) {
            JOptionPane.showMessageDialog(this, "Login failed: " + e.getMessage(),
                    "Error", JOptionPane.ERROR_MESSAGE);
            log("Login failed: " + e.getMessage());
            cleanup();
        }
    }

    private void startUdpListener() {
        new Thread(() -> {
            byte[] buffer = new byte[1024];
            while (socket != null && !socket.isClosed()) {
                try {
                    DatagramPacket packet = new DatagramPacket(buffer, buffer.length);
                    udpSocket.receive(packet);
                    String msg = new String(packet.getData(), 0, packet.getLength());

                    if (msg.startsWith("NOTIFY NEWMAIL")) {
                        log("New mail notification received");
                        SwingUtilities.invokeLater(() -> {
                            refreshCurrentFolder();
                            JOptionPane.showMessageDialog(this, "You have new mail!",
                                    "New Mail", JOptionPane.INFORMATION_MESSAGE);
                        });
                    }
                } catch (IOException e) {
                    if (socket != null && !socket.isClosed()) {
                        log("UDP error: " + e.getMessage());
                    }
                    break;
                }
            }
        }).start();
    }

    private void startStatusUpdateTimer() {
        javax.swing.Timer timer = new javax.swing.Timer(5000, e -> {
            updateStatus();
            // Auto-refresh online users every 5 seconds
            new Thread(() -> refreshOnlineUsers()).start();
        });
        timer.start();
    }

    private void updateStatus() {
        if (socket == null) return;

        long elapsed = (System.currentTimeMillis() - loginTime) / 1000;
        String lastLogin = lastLoginTime > 0 ?
                new SimpleDateFormat("yyyy-MM-dd HH:mm:ss").format(new Date(lastLoginTime)) : "Never";

        statusLabel.setText(String.format(" Connected to %s:%d | User: %s | Status: %s | Elapsed: %ds | Last Login: %s",
                serverField.getText(), Integer.parseInt(portField.getText()), username, currentStatus, elapsed, lastLogin));
    }

    private void changeStatus() {
        String newStatus = (String) statusCombo.getSelectedItem();
        if (newStatus != null && !newStatus.equals(currentStatus)) {
            currentStatus = newStatus;
            sendCommand("SETSTAT " + newStatus);
            log("Status changed to: " + newStatus);
            updateStatus();
            // Immediately refresh online users to show change
            new Thread(() -> refreshOnlineUsers()).start();
        }
    }

    private void refreshOnlineUsers() {
        if (socket == null || socket.isClosed()) {
            return;
        }

        try {
            sendCommand("WHO");
            String response = in.readLine();
            if (response == null || !response.startsWith("212")) return;

            List<Object[]> users = new ArrayList<>();

            while ((response = in.readLine()) != null && !response.equals("212 END")) {
                if (response.startsWith("212U")) {
                    String[] parts = response.substring(5).split(" ");
                    if (parts.length >= 2) {
                        users.add(new Object[]{parts[0], parts[1]});
                    }
                }
            }

            SwingUtilities.invokeLater(() -> {
                onlineModel.setRowCount(0);
                for (Object[] user : users) {
                    onlineModel.addRow(user);
                }
            });

        } catch (Exception e) {
            log("Error refreshing users: " + e.getMessage());
        }
    }

    private void refreshCurrentFolder() {
        new Thread(() -> {
            int tab = folderTabs.getSelectedIndex();
            if (tab == 0) refreshInbox();
            else if (tab == 1) refreshSent();
            else if (tab == 2) refreshArchive();
        }).start();
    }

    private void refreshAll() {
        new Thread(() -> {
            refreshInbox();
            refreshSent();
            refreshArchive();
            SwingUtilities.invokeLater(() -> refreshOnlineUsers());
        }).start();
    }

    private void refreshInbox() {
        if (socket == null || socket.isClosed()) {
            log("Not connected to server");
            return;
        }

        try {
            sendCommand("LIST ALL");

            String response;
            List<MessageInfo> tempMessages = new ArrayList<>();

            while ((response = in.readLine()) != null && !response.equals("213 END")) {
                if (response.startsWith("213 ")) {
                    String[] parts = response.substring(4).split(" ");
                    if (parts.length >= 4) {
                        MessageInfo msg = new MessageInfo();
                        msg.id = parts[0];
                        msg.from = parts[1];
                        msg.size = parts[2];
                        msg.timestamp = Long.parseLong(parts[3]);
                        // Check if archived flag is present
                        boolean isArchived = parts.length > 4 && parts[4].equals("true");
                        msg.folder = "inbox";

                        // Only add inbox messages (TO user, not archived)
                        if (!isArchived) {
                            tempMessages.add(msg);
                        }
                    }
                }
            }

            // Clear table on GUI thread
            SwingUtilities.invokeLater(() -> {
                inboxModel.setRowCount(0);
                allMessages.clear();
            });

            // Get details for inbox messages
            for (MessageInfo msg : tempMessages) {
                try {
                    sendCommand("RETR " + msg.id);
                    String header = in.readLine();

                    if (header != null && header.startsWith("214 ")) {
                        msg.subject = extractField(header, "SUBJ:");
                        msg.to = extractField(header, "TO:");
                        msg.from = extractField(header, "FROM:");

                        // Skip body reading for list
                        String bodyLenLine = in.readLine(); // BODYLEN
                        String bodyMarker = in.readLine(); // BODY

                        StringBuilder bodyBuilder = new StringBuilder();
                        String line;
                        while ((line = in.readLine()) != null && !line.equals("214 END")) {
                            if (bodyBuilder.length() > 0) bodyBuilder.append("\n");
                            bodyBuilder.append(line);
                        }
                        msg.body = bodyBuilder.toString();

                        // Only show if TO this user
                        if (msg.to != null && msg.to.contains(username) && matchesSearch(msg)) {
                            MessageInfo finalMsg = msg;
                            SwingUtilities.invokeLater(() -> {
                                String date = new SimpleDateFormat("yyyy-MM-dd HH:mm").format(new Date(finalMsg.timestamp));
                                inboxModel.addRow(new Object[]{finalMsg.id, finalMsg.from, finalMsg.subject, date, finalMsg.size + " bytes"});
                                allMessages.add(finalMsg);
                            });
                        }
                    }
                } catch (Exception e) {
                    log("Error getting message " + msg.id + ": " + e.getMessage());
                }
            }

            SwingUtilities.invokeLater(() -> {
                log("Refreshed inbox (" + inboxModel.getRowCount() + " messages)");
            });
        } catch (Exception e) {
            log("Error refreshing inbox: " + e.getMessage());
            e.printStackTrace();
        }
    }

    private void refreshSent() {
        if (socket == null || socket.isClosed()) {
            log("Not connected to server");
            return;
        }

        try {
            sendCommand("LIST ALL");

            String response;
            List<MessageInfo> tempMessages = new ArrayList<>();

            while ((response = in.readLine()) != null && !response.equals("213 END")) {
                if (response.startsWith("213 ")) {
                    String[] parts = response.substring(4).split(" ");
                    if (parts.length >= 4) {
                        String from = parts[1];
                        boolean isArchived = parts.length > 4 && parts[4].equals("true");

                        // Only show messages FROM this user and NOT archived
                        if (from.equals(username) && !isArchived) {
                            MessageInfo msg = new MessageInfo();
                            msg.id = parts[0];
                            msg.from = from;
                            msg.size = parts[2];
                            msg.timestamp = Long.parseLong(parts[3]);
                            msg.folder = "sent";
                            tempMessages.add(msg);
                        }
                    }
                }
            }

            SwingUtilities.invokeLater(() -> sentModel.setRowCount(0));

            // Get details for sent messages
            for (MessageInfo msg : tempMessages) {
                try {
                    sendCommand("RETR " + msg.id);
                    String header = in.readLine();

                    if (header != null && header.startsWith("214 ")) {
                        msg.subject = extractField(header, "SUBJ:");
                        msg.to = extractField(header, "TO:");

                        // Skip body
                        String bodyLenLine = in.readLine();
                        String bodyMarker = in.readLine();

                        StringBuilder bodyBuilder = new StringBuilder();
                        String line;
                        while ((line = in.readLine()) != null && !line.equals("214 END")) {
                            if (bodyBuilder.length() > 0) bodyBuilder.append("\n");
                            bodyBuilder.append(line);
                        }
                        msg.body = bodyBuilder.toString();

                        if (matchesSearch(msg)) {
                            MessageInfo finalMsg = msg;
                            SwingUtilities.invokeLater(() -> {
                                String date = new SimpleDateFormat("yyyy-MM-dd HH:mm").format(new Date(finalMsg.timestamp));
                                sentModel.addRow(new Object[]{finalMsg.id, finalMsg.to, finalMsg.subject, date, finalMsg.size + " bytes"});
                            });
                        }
                    }
                } catch (Exception e) {
                    log("Error getting sent message " + msg.id + ": " + e.getMessage());
                }
            }

            SwingUtilities.invokeLater(() -> {
                log("Refreshed sent (" + sentModel.getRowCount() + " messages)");
            });
        } catch (Exception e) {
            log("Error refreshing sent: " + e.getMessage());
            e.printStackTrace();
        }
    }

    private void refreshArchive() {
        if (socket == null || socket.isClosed()) {
            log("Not connected to server");
            return;
        }

        try {
            sendCommand("LIST ALL");

            String response;
            List<MessageInfo> tempMessages = new ArrayList<>();

            while ((response = in.readLine()) != null && !response.equals("213 END")) {
                if (response.startsWith("213 ")) {
                    String[] parts = response.substring(4).split(" ");
                    if (parts.length >= 5) {
                        boolean isArchived = parts[4].equals("true");

                        // Only get archived messages
                        if (isArchived) {
                            MessageInfo msg = new MessageInfo();
                            msg.id = parts[0];
                            msg.from = parts[1];
                            msg.size = parts[2];
                            msg.timestamp = Long.parseLong(parts[3]);
                            msg.folder = "archive";
                            tempMessages.add(msg);
                        }
                    }
                }
            }

            SwingUtilities.invokeLater(() -> archiveModel.setRowCount(0));

            // Get details for archived messages
            for (MessageInfo msg : tempMessages) {
                try {
                    sendCommand("RETR " + msg.id);
                    String header = in.readLine();

                    if (header != null && header.startsWith("214 ")) {
                        msg.subject = extractField(header, "SUBJ:");
                        msg.to = extractField(header, "TO:");
                        msg.from = extractField(header, "FROM:");

                        // Skip body
                        String bodyLenLine = in.readLine();
                        String bodyMarker = in.readLine();

                        StringBuilder bodyBuilder = new StringBuilder();
                        String line;
                        while ((line = in.readLine()) != null && !line.equals("214 END")) {
                            if (bodyBuilder.length() > 0) bodyBuilder.append("\n");
                            bodyBuilder.append(line);
                        }
                        msg.body = bodyBuilder.toString();

                        // Show archived messages where user is involved
                        boolean isForUser = (msg.to != null && msg.to.contains(username)) || msg.from.equals(username);

                        if (isForUser && matchesSearch(msg)) {
                            MessageInfo finalMsg = msg;
                            SwingUtilities.invokeLater(() -> {
                                String date = new SimpleDateFormat("yyyy-MM-dd HH:mm").format(new Date(finalMsg.timestamp));
                                archiveModel.addRow(new Object[]{finalMsg.id, finalMsg.from, finalMsg.subject, date, finalMsg.size + " bytes"});
                            });
                        }
                    }
                } catch (Exception e) {
                    log("Error getting archived message " + msg.id + ": " + e.getMessage());
                }
            }

            SwingUtilities.invokeLater(() -> {
                log("Refreshed archive (" + archiveModel.getRowCount() + " messages)");
            });
        } catch (Exception e) {
            log("Error refreshing archive: " + e.getMessage());
            e.printStackTrace();
        }
    }

    private void getMessageDetails(MessageInfo msg) {
        try {
            sendCommand("RETR " + msg.id);
            String header = in.readLine();

            if (header != null && header.startsWith("214 ")) {
                msg.subject = extractField(header, "SUBJ:");
                msg.to = extractField(header, "TO:");

                String bodyLenLine = in.readLine();
                if (bodyLenLine != null && bodyLenLine.startsWith("214 BODYLEN")) {
                    String bodyMarker = in.readLine(); // "214 BODY"

                    int len = Integer.parseInt(bodyLenLine.split(" ")[2]);

                    // Read body content
                    StringBuilder bodyBuilder = new StringBuilder();
                    String line;
                    while ((line = in.readLine()) != null && !line.equals("214 END")) {
                        if (bodyBuilder.length() > 0) {
                            bodyBuilder.append("\n");
                        }
                        bodyBuilder.append(line);
                    }
                    msg.body = bodyBuilder.toString();
                }
            } else if (header != null && header.startsWith("500")) {
                // Message not found or error
                msg.subject = "Error";
                msg.to = "";
                msg.body = "";
            }
        } catch (Exception e) {
            log("Error getting message details: " + e.getMessage());
            msg.subject = "Error loading";
            msg.to = "";
            msg.body = "";
        }
    }

    private String extractField(String header, String field) {
        int start = header.indexOf(field);
        if (start == -1) return "";
        start += field.length();
        int end = header.indexOf(" ", start);
        if (end == -1) end = header.length();
        return header.substring(start, end).trim();
    }

    private void viewMessage() {
        JTable currentTable = getCurrentTable();
        int row = currentTable.getSelectedRow();
        if (row == -1) return;

        String msgId = (String) currentTable.getValueAt(row, 0);

        try {
            sendCommand("RETR " + msgId);
            String header = in.readLine();

            if (header != null && header.startsWith("214 ")) {
                String from = extractField(header, "FROM:");
                String to = extractField(header, "TO:");
                String subject = extractField(header, "SUBJ:");
                String timeStr = extractField(header, "TIME:");

                String bodyLenLine = in.readLine();
                String bodyMarker = in.readLine(); // "214 BODY"

                // Read body
                StringBuilder bodyBuilder = new StringBuilder();
                String line;
                while ((line = in.readLine()) != null && !line.equals("214 END")) {
                    if (bodyBuilder.length() > 0) {
                        bodyBuilder.append("\n");
                    }
                    bodyBuilder.append(line);
                }

                String body = bodyBuilder.toString();
                long timestamp = Long.parseLong(timeStr);

                messageBodyArea.setText("From: " + from + "\n" +
                        "To: " + to + "\n" +
                        "Subject: " + subject + "\n" +
                        "Date: " + new SimpleDateFormat("yyyy-MM-dd HH:mm:ss").format(new Date(timestamp)) + "\n" +
                        "────────────────────────────────\n\n" +
                        body);
                log("Viewed message ID: " + msgId);
            } else {
                messageBodyArea.setText("Error loading message: " + (header != null ? header : "No response"));
            }
        } catch (Exception e) {
            log("Error viewing message: " + e.getMessage());
            e.printStackTrace();
            messageBodyArea.setText("Error loading message: " + e.getMessage());
        }
    }

    private void sendMessage() {
        String to = composeToField.getText().trim();
        String subject = composeSubjectField.getText().trim();
        String body = composeBodyArea.getText();

        if (to.isEmpty() || subject.isEmpty()) {
            JOptionPane.showMessageDialog(this, "To and Subject are required!",
                    "Error", JOptionPane.ERROR_MESSAGE);
            return;
        }

        try {
            sendCommand("SEND");
            String response = in.readLine();

            if (response != null && response.startsWith("354")) {
                // Send header
                String header = String.format("FROM:%s TO:%s SUBJ:%s BODYLEN:%d",
                        username, to, subject, body.length());
                out.println(header);
                out.flush();

                // Wait for "354 BODY" confirmation
                response = in.readLine();
                if (response != null && response.startsWith("354")) {
                    // Now send body
                    out.print(body);
                    out.flush();

                    // Wait for final response
                    response = in.readLine();
                    if (response != null && response.startsWith("250")) {
                        String msgId = response.split(" ").length > 2 ? response.split(" ")[2] : "unknown";
                        log("Message sent successfully. ID: " + msgId);
                        JOptionPane.showMessageDialog(this, "Message sent!",
                                "Success", JOptionPane.INFORMATION_MESSAGE);
                        clearCompose();

                        // Refresh sent folder in background
                        new Thread(() -> refreshSent()).start();
                    } else {
                        throw new Exception("Send failed: " + response);
                    }
                } else {
                    throw new Exception("Expected 354 BODY, got: " + response);
                }
            } else {
                throw new Exception("Send failed: " + response);
            }
        } catch (Exception e) {
            log("Error sending message: " + e.getMessage());
            e.printStackTrace();
            JOptionPane.showMessageDialog(this, "Failed to send: " + e.getMessage(),
                    "Error", JOptionPane.ERROR_MESSAGE);
        }
    }

    private void clearCompose() {
        composeToField.setText("");
        composeSubjectField.setText("");
        composeBodyArea.setText("");
    }

    private void archiveSelected() {
        int row = inboxTable.getSelectedRow();
        if (row == -1) return;

        String msgId = (String) inboxTable.getValueAt(row, 0);
        sendCommand("DELE " + msgId);

        try {
            String response = in.readLine();
            if (response.startsWith("250")) {
                log("Archived message ID: " + msgId);
                refreshInbox();
            }
        } catch (IOException e) {
            log("Error archiving: " + e.getMessage());
        }
    }

    private void restoreSelected() {
        int row = archiveTable.getSelectedRow();
        if (row == -1) return;

        String msgId = (String) archiveTable.getValueAt(row, 0);
        sendCommand("RESTORE " + msgId);

        try {
            String response = in.readLine();
            if (response.startsWith("250")) {
                log("Restored message ID: " + msgId);
                refreshArchive();
                refreshInbox();
            }
        } catch (IOException e) {
            log("Error restoring: " + e.getMessage());
        }
    }

    private void performSearch() {
        refreshCurrentFolder();
    }

    private boolean matchesSearch(MessageInfo msg) {
        String search = searchField.getText().trim().toLowerCase();
        if (search.isEmpty()) return true;

        return (msg.from != null && msg.from.toLowerCase().contains(search)) ||
                (msg.subject != null && msg.subject.toLowerCase().contains(search)) ||
                (msg.to != null && msg.to.toLowerCase().contains(search));
    }

    private void exportHistory() {
        String correspondent = JOptionPane.showInputDialog(this, "Enter correspondent username:");
        if (correspondent == null || correspondent.trim().isEmpty()) return;

        try {
            String filename = username + "_" + correspondent + "_history.txt";
            PrintWriter pw = new PrintWriter(new FileWriter(filename));

            pw.println("MailLite Conversation History");
            pw.println("Between: " + username + " and " + correspondent);
            pw.println("Exported: " + new SimpleDateFormat("yyyy-MM-dd HH:mm:ss").format(new Date()));
            pw.println("═══════════════════════════════════════════════════════════\n");

            for (MessageInfo msg : allMessages) {
                if (msg.from.equals(correspondent) || msg.to.contains(correspondent)) {
                    pw.println("Date: " + new SimpleDateFormat("yyyy-MM-dd HH:mm:ss").format(new Date(msg.timestamp)));
                    pw.println("From: " + msg.from);
                    pw.println("To: " + msg.to);
                    pw.println("Subject: " + msg.subject);
                    pw.println("───────────────────────────────────────────");
                    pw.println(msg.body);
                    pw.println("\n═══════════════════════════════════════════════════════════\n");
                }
            }

            pw.close();
            log("Exported history to: " + filename);
            JOptionPane.showMessageDialog(this, "History exported to: " + filename,
                    "Success", JOptionPane.INFORMATION_MESSAGE);
        } catch (IOException e) {
            log("Error exporting history: " + e.getMessage());
        }
    }

    private void exportLog() {
        try {
            String filename = username + "_log_" + System.currentTimeMillis() + ".txt";
            PrintWriter pw = new PrintWriter(new FileWriter(filename));
            pw.println(logArea.getText());
            pw.close();
            log("Log exported to: " + filename);
            JOptionPane.showMessageDialog(this, "Log exported to: " + filename,
                    "Success", JOptionPane.INFORMATION_MESSAGE);
        } catch (IOException e) {
            log("Error exporting log: " + e.getMessage());
        }
    }

    private JTable getCurrentTable() {
        int tab = folderTabs.getSelectedIndex();
        if (tab == 0) return inboxTable;
        if (tab == 1) return sentTable;
        return archiveTable;
    }

    private void logout() {
        if (socket != null) {
            sendCommand("QUIT");
            log("Logged out");
        }
        cleanup();

        // Return to login screen
        remove(mainPanel);
        add(loginPanel, BorderLayout.CENTER);
        loginPanel.setVisible(true);
        revalidate();
        repaint();
    }

    private void cleanup() {
        try {
            if (socket != null) socket.close();
            if (udpSocket != null) udpSocket.close();
            socket = null;
        } catch (IOException e) {
            log("Cleanup error: " + e.getMessage());
        }
    }

    private void sendCommand(String command) {
        if (out != null) {
            out.println(command);
        }
    }

    private void log(String message) {
        String timestamp = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss").format(new Date());
        String logMsg = "[" + timestamp + "] " + message;
        SwingUtilities.invokeLater(() -> {
            logArea.append(logMsg + "\n");
            logArea.setCaretPosition(logArea.getDocument().getLength());
        });
        System.out.println(logMsg);
    }

    static class MessageInfo {
        String id;
        String from;
        String to;
        String subject;
        String body;
        String size;
        long timestamp;
        String folder;
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> new MailLiteClient());
    }
}