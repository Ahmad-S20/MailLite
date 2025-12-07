package com.example.maillite;

import java.io.*;
import java.net.*;
import java.nio.file.*;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.List;
import java.util.concurrent.*;
import javax.swing.*;
import javax.swing.Timer;
import javax.swing.table.*;
import java.awt.*;
import java.awt.event.*;
import java.util.concurrent.atomic.AtomicInteger;

    //172.23.41.140

public class MailLiteServer extends JFrame {
    private static final int TCP_PORT = 5000;
    private static final int MAX_MESSAGE_SIZE = 64 * 1024; // 64KB
    private static final String DATA_DIR = "server_data";
    private static final String CONFIG_FILE = "server_data/config.txt";

    private ServerSocket serverSocket;
    private Map<String, User> users = new ConcurrentHashMap<>();
    private Map<String, ClientHandler> activeClients = new ConcurrentHashMap<>();
    private Map<String, List<Message>> mailboxes = new ConcurrentHashMap<>();
    private AtomicInteger messageIdCounter = new AtomicInteger(1);  //thread-safe message ID generator.
    private ExecutorService threadPool = Executors.newCachedThreadPool();

    private JTextArea logArea;
    private DefaultTableModel onlineUsersModel;
    private JTable onlineUsersTable;
    private JButton startServerBtn, stopServerBtn, addUserBtn, removeUserBtn;
    private JTextField cleanupMinutesField, udpPortField;
    private JButton saveConfigBtn;

    private volatile boolean running = false;
    private int cleanupMinutes = 2; // MINUTES for testing
    private Timer cleanupTimer;
    private Timer onlineUsersRefreshTimer;

    public MailLiteServer() {
        setupGUI();
        loadConfig();
        loadUsers();
        loadMailboxes();
        startCleanupTimer();
        startOnlineUsersRefresh();
    }

    private void setupGUI() {
        setTitle("Server");
        setSize(1200, 700);
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setLayout(new BorderLayout(10, 10));

        // Main container with padding
        JPanel mainContainer = new JPanel(new BorderLayout(10, 10));
        mainContainer.setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));

        // Left Panel - Online Users and Controls
        JPanel leftPanel = new JPanel(new BorderLayout(5, 5));
        leftPanel.setPreferredSize(new Dimension(500, 0));

        // Server Control Buttons
        JPanel controlPanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 5));
        startServerBtn = new JButton("Start Server");
        stopServerBtn = new JButton("Stop Server");
        stopServerBtn.setEnabled(false);

        startServerBtn.addActionListener(e -> startServer());
        stopServerBtn.addActionListener(e -> stopServer());

        controlPanel.add(startServerBtn);
        controlPanel.add(stopServerBtn);
        leftPanel.add(controlPanel, BorderLayout.NORTH);

        // Online Users Table
        JPanel onlinePanel = new JPanel(new BorderLayout());
        onlinePanel.setBorder(BorderFactory.createTitledBorder("Online Users"));

        String[] columns = {"Username", "Status", "Last Seen"};
        onlineUsersModel = new DefaultTableModel(columns, 0) {
            public boolean isCellEditable(int row, int col) { return false; }
        };
        onlineUsersTable = new JTable(onlineUsersModel);
        onlineUsersTable.setRowHeight(25);
        onlineUsersTable.getColumnModel().getColumn(0).setPreferredWidth(120);
        onlineUsersTable.getColumnModel().getColumn(1).setPreferredWidth(80);
        onlineUsersTable.getColumnModel().getColumn(2).setPreferredWidth(80);

        JScrollPane onlineScroll = new JScrollPane(onlineUsersTable);
        onlinePanel.add(onlineScroll, BorderLayout.CENTER);

        // User Management Buttons
        JPanel userButtons = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 5));
        addUserBtn = new JButton("Add User");
        removeUserBtn = new JButton("Remove User");

        addUserBtn.addActionListener(e -> addUser());
        removeUserBtn.addActionListener(e -> removeUser());

        userButtons.add(addUserBtn);
        userButtons.add(removeUserBtn);
        onlinePanel.add(userButtons, BorderLayout.SOUTH);

        leftPanel.add(onlinePanel, BorderLayout.CENTER);

        mainContainer.add(leftPanel, BorderLayout.WEST);

        // Right Panel - Logs and Configuration
        JPanel rightPanel = new JPanel(new BorderLayout(5, 5));
        rightPanel.setBackground(new Color(248, 249, 250));

        // Logs Panel
        JPanel logsPanel = new JPanel(new BorderLayout(5, 5));
        logsPanel.setBackground(Color.WHITE);
        logsPanel.setBorder(BorderFactory.createLineBorder(new Color(220, 220, 220), 1));

        JLabel logsTitle = new JLabel("📋 Server Logs");
        logsTitle.setFont(new Font("Segoe UI", Font.BOLD, 16));
        logsTitle.setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));
        logsTitle.setBackground(Color.WHITE);
        logsTitle.setOpaque(true);
        logsPanel.add(logsTitle, BorderLayout.NORTH);

        logArea = new JTextArea();
        logArea.setEditable(false);
        logArea.setFont(new Font("Consolas", Font.PLAIN, 12));
        logArea.setBackground(new Color(250, 250, 250));
        logArea.setBorder(BorderFactory.createEmptyBorder(5, 5, 5, 5));
        JScrollPane logScroll = new JScrollPane(logArea);
        logScroll.setPreferredSize(new Dimension(0, 350));
        logScroll.setBorder(null);
        logsPanel.add(logScroll, BorderLayout.CENTER);

        rightPanel.add(logsPanel, BorderLayout.CENTER);

        // Configuration Panel
        JPanel configPanel = new JPanel(new GridBagLayout());
        configPanel.setBackground(Color.WHITE);
        configPanel.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(220, 220, 220), 1),
                BorderFactory.createEmptyBorder(10, 10, 10, 10)));
        configPanel.setPreferredSize(new Dimension(0, 180));

        JLabel configTitle = new JLabel("⚙️ Configuration");
        configTitle.setFont(new Font("Segoe UI", Font.BOLD, 16));

        GridBagConstraints gbc = new GridBagConstraints();
        gbc.gridx = 0; gbc.gridy = 0; gbc.gridwidth = 2;
        gbc.anchor = GridBagConstraints.WEST;
        gbc.insets = new Insets(0, 0, 15, 0);
        configPanel.add(configTitle, gbc);

        gbc.gridwidth = 1;
        gbc.insets = new Insets(8, 10, 8, 10);
        gbc.anchor = GridBagConstraints.WEST;
        gbc.fill = GridBagConstraints.HORIZONTAL;

        // Cleanup Days
        gbc.gridx = 0; gbc.gridy = 1;
        gbc.weightx = 0;
        JLabel cleanupLabel = new JLabel("Cleanup (Minutes):");
        cleanupLabel.setFont(new Font("Segoe UI", Font.PLAIN, 13));
        configPanel.add(cleanupLabel, gbc);

        gbc.gridx = 1;
        gbc.weightx = 1;
        cleanupMinutesField = new JTextField(String.valueOf(cleanupMinutes), 10);
        cleanupMinutesField.setFont(new Font("Segoe UI", Font.PLAIN, 13));
        cleanupMinutesField.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(200, 200, 200), 1),
                BorderFactory.createEmptyBorder(5, 8, 5, 8)));
        configPanel.add(cleanupMinutesField, gbc);

        // UDP Port
        gbc.gridx = 0; gbc.gridy = 2;
        gbc.weightx = 0;
        JLabel udpLabel = new JLabel("UDP Port:");
        udpLabel.setFont(new Font("Segoe UI", Font.PLAIN, 13));
        configPanel.add(udpLabel, gbc);

        gbc.gridx = 1;
        gbc.weightx = 1;
        udpPortField = new JTextField("10000", 10);
        udpPortField.setFont(new Font("Segoe UI", Font.PLAIN, 13));
        udpPortField.setEditable(false);
        udpPortField.setBackground(new Color(240, 240, 240));
        udpPortField.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(200, 200, 200), 1),
                BorderFactory.createEmptyBorder(5, 8, 5, 8)));
        configPanel.add(udpPortField, gbc);

        // Save Button
        gbc.gridx = 0; gbc.gridy = 3;
        gbc.gridwidth = 2;
        gbc.anchor = GridBagConstraints.EAST;
        gbc.fill = GridBagConstraints.NONE;
        gbc.insets = new Insets(15, 10, 5, 10);
        saveConfigBtn = new JButton("💾 Save");
        saveConfigBtn.setFont(new Font("Segoe UI", Font.BOLD, 13));
        saveConfigBtn.setBackground(new Color(40, 167, 69));
        saveConfigBtn.setForeground(Color.WHITE);
        saveConfigBtn.setFocusPainted(false);
        saveConfigBtn.setBorderPainted(false);
        saveConfigBtn.setPreferredSize(new Dimension(100, 35));
        saveConfigBtn.setCursor(new Cursor(Cursor.HAND_CURSOR));
        saveConfigBtn.addActionListener(e -> saveConfig());
        configPanel.add(saveConfigBtn, gbc);

        rightPanel.add(configPanel, BorderLayout.SOUTH);

        mainContainer.add(rightPanel, BorderLayout.CENTER);

        add(mainContainer, BorderLayout.CENTER);

        setVisible(true);

        log("Server initialized");
    }

    private void log(String message) {
        String timestamp = new SimpleDateFormat("HH:mm:ss").format(new Date());
        String logMsg = "[" + timestamp + "] " + message;
        SwingUtilities.invokeLater(() -> { // cause the Swing (JFrame, JButton, JTextArea…) is NOT thread-safe.
            logArea.append(logMsg + "\n");
            logArea.setCaretPosition(logArea.getDocument().getLength());
        });
        System.out.println(logMsg);
    }

    private void loadConfig() {
        File configFile = new File(CONFIG_FILE);
        if (configFile.exists()) {
            try (BufferedReader br = new BufferedReader(new FileReader(configFile))) {
                String line;
                while ((line = br.readLine()) != null) {
                    if (line.startsWith("CLEANUP_MINUTES=")) {
                        cleanupMinutes = Integer.parseInt(line.substring(16));
                        cleanupMinutesField.setText(String.valueOf(cleanupMinutes));
                    }
                }
                log("Configuration loaded: Cleanup = " + cleanupMinutes + " minutes");
            } catch (IOException e) {
                log("Error loading config: " + e.getMessage());
            }
        }
    }

    private void saveConfig() {
        try {
            new File(DATA_DIR).mkdirs();
            try (PrintWriter pw = new PrintWriter(new FileWriter(CONFIG_FILE))) {
                cleanupMinutes = Integer.parseInt(cleanupMinutesField.getText().trim());
                pw.println("CLEANUP_MINUTES=" + cleanupMinutes);
                log("Configuration saved: Cleanup = " + cleanupMinutes + " minutes");
                JOptionPane.showMessageDialog(this, "Configuration saved successfully!\nArchived messages will be deleted after " + cleanupMinutes + " minutes.",
                        "Success", JOptionPane.INFORMATION_MESSAGE);
            }
        } catch (NumberFormatException e) {
            JOptionPane.showMessageDialog(this, "Invalid number format!",
                    "Error", JOptionPane.ERROR_MESSAGE);
        } catch (IOException e) {
            log("Error saving config: " + e.getMessage());
            JOptionPane.showMessageDialog(this, "Error saving configuration!",
                    "Error", JOptionPane.ERROR_MESSAGE);
        }
    }

    private void addUser() {
        JTextField usernameField = new JTextField();
        JPasswordField passwordField = new JPasswordField();
        Object[] message = {
                "Username:", usernameField,
                "Password:", passwordField
        };

        int option = JOptionPane.showConfirmDialog(this, message, "Add User", JOptionPane.OK_CANCEL_OPTION);
        if (option == JOptionPane.OK_OPTION) {
            String username = usernameField.getText().trim();
            String password = new String(passwordField.getPassword());

            if (username.isEmpty() || password.isEmpty()) {
                JOptionPane.showMessageDialog(this, "Username and password cannot be empty!");
                return;
            }

            if (users.containsKey(username)) {
                JOptionPane.showMessageDialog(this, "Username already exists!");
                return;
            }

            users.put(username, new User(username, password));
            mailboxes.put(username, new ArrayList<>());
            saveUsers();
            log("Added user: " + username);
            refreshOnlineUsersTable();
        }
    }

    private void removeUser() {
        String selected = JOptionPane.showInputDialog(this, "Enter username to remove:");
        if (selected != null && !selected.trim().isEmpty()) {
            selected = selected.trim();
            if (users.containsKey(selected)) {
                // Check if user is online
                if (activeClients.containsKey(selected)) {
                    JOptionPane.showMessageDialog(this, "Cannot remove user while online!",
                            "Error", JOptionPane.ERROR_MESSAGE);
                    return;
                }

                users.remove(selected);
                mailboxes.remove(selected);
                saveUsers();

                // Delete user's mail file
                File mailFile = new File(DATA_DIR, selected + "_mail.txt");
                if (mailFile.exists()) {
                    mailFile.delete();
                }

                log("Removed user: " + selected);
                refreshOnlineUsersTable();
            } else {
                JOptionPane.showMessageDialog(this, "User not found!");
            }
        }
    }

    private void startServer() {
        if (running) {
            log("Server is already running");
            return;
        }

        threadPool.submit(() -> {
            try {
                serverSocket = new ServerSocket(TCP_PORT);
                running = true;
                log("Server started on port " + TCP_PORT);

                SwingUtilities.invokeLater(() -> {
                    startServerBtn.setEnabled(false);
                    stopServerBtn.setEnabled(true);
                });

                while (running) {
                    try {
                        Socket clientSocket = serverSocket.accept();
                        ClientHandler handler = new ClientHandler(clientSocket);
                        threadPool.submit(handler);
                    } catch (IOException e) {
                        if (running) {
                            log("Error accepting client: " + e.getMessage());
                        }
                    }
                }
            } catch (IOException e) {
                log("Server error: " + e.getMessage());
                SwingUtilities.invokeLater(() -> {
                    startServerBtn.setEnabled(true);
                    stopServerBtn.setEnabled(false);
                });
            }
        });
    }

    private void stopServer() {
        if (!running) {
            log("Server is not running");
            return;
        }

        running = false;
        try {
            if (serverSocket != null && !serverSocket.isClosed()) {
                serverSocket.close();
            }

            // Disconnect all clients
            for (ClientHandler handler : activeClients.values()) {
                handler.cleanup();
            }
            activeClients.clear();

            log("Server stopped");
            startServerBtn.setEnabled(true);
            stopServerBtn.setEnabled(false);
            refreshOnlineUsersTable();
        } catch (IOException e) {
            log("Error stopping server: " + e.getMessage());
        }
    }

    private void startCleanupTimer() {
        // Check every 30 seconds for cleanup
        cleanupTimer = new Timer(30000, e -> performCleanup());
        cleanupTimer.start();
        log("Cleanup timer started (checks every 30 seconds)");
    }

    private void performCleanup() {
        if (!running) return;

        int deletedCount = 0;
        // Calculate cutoff time: current time - cleanup minutes
        long cutoffTime = System.currentTimeMillis() - (cleanupMinutes * 60L * 1000);

        for (Map.Entry<String, List<Message>> entry : mailboxes.entrySet()) {
            List<Message> messages = entry.getValue();
            Iterator<Message> iterator = messages.iterator();

            while (iterator.hasNext()) {
                Message msg = iterator.next();
                if (msg.isArchived && msg.archivedTime > 0 && msg.archivedTime < cutoffTime) {
                    log("Deleting message ID " + msg.id + " from " + entry.getKey() +
                            " (archived " + ((System.currentTimeMillis() - msg.archivedTime) / 60000) + " minutes ago)");
                    iterator.remove();
                    deletedCount++;
                }
            }

            if (deletedCount > 0) {
                saveMailbox(entry.getKey());
            }
        }

        if (deletedCount > 0) {
            log("Cleanup: Deleted " + deletedCount + " archived messages older than " + cleanupMinutes + " minutes");
        }
    }

    private void startOnlineUsersRefresh() {
        onlineUsersRefreshTimer = new Timer(2000, e -> refreshOnlineUsersTable());
        onlineUsersRefreshTimer.start();
    }

    private void refreshOnlineUsersTable() {
        SwingUtilities.invokeLater(() -> {
            onlineUsersModel.setRowCount(0); //Clear the table

            SimpleDateFormat timeFormat = new SimpleDateFormat("HH.mm");

            // First, add all ONLINE users (in activeClients)
            for (Map.Entry<String, ClientHandler> entry : activeClients.entrySet()) {
                User user = users.get(entry.getKey());
                if (user != null) {
                    String status = user.status;
                    String lastSeen = user.lastSeen > 0 ? timeFormat.format(new Date(user.lastSeen)) : "-";

                    onlineUsersModel.addRow(new Object[]{
                            entry.getKey(),
                            status,
                            lastSeen
                    });
                }
            }

            for (Map.Entry<String, User> entry : users.entrySet()) {
                if (!activeClients.containsKey(entry.getKey())) {
                    User user = entry.getValue();
                    String lastSeen = user.lastSeen > 0 ? timeFormat.format(new Date(user.lastSeen)) : "-";

                    onlineUsersModel.addRow(new Object[]{
                            entry.getKey(),
                            "Offline",
                            lastSeen
                    });
                }
            }
        });
    }

    private void loadUsers() {
        File file = new File(DATA_DIR, "users.txt");
        if (file.exists()) {
            try (BufferedReader br = new BufferedReader(new FileReader(file))) {
                String line;
                while ((line = br.readLine()) != null) {
                    String[] parts = line.split("\\|");
                    if (parts.length >= 2) {
                        User user = new User(parts[0], parts[1]);
                        users.put(parts[0], user);
                        mailboxes.put(parts[0], new ArrayList<>());
                    }
                }
                log("Loaded " + users.size() + " users");
            } catch (IOException e) {
                log("Error loading users: " + e.getMessage());
            }
        } else {
            // Create default users
            new File(DATA_DIR).mkdirs();
            users.put("alice", new User("alice", "pass123"));
            users.put("bob", new User("bob", "pass456"));
            users.put("carol", new User("carol", "pass789"));
            users.put("dave", new User("dave", "pass000"));

            for (String username : users.keySet()) {
                mailboxes.put(username, new ArrayList<>());
            }
            saveUsers();
            log("Created default users");
        }
        refreshOnlineUsersTable();
    }

    private void saveUsers() {
        try {
            new File(DATA_DIR).mkdirs();
            try (PrintWriter pw = new PrintWriter(new FileWriter(DATA_DIR + "/users.txt"))) {
                for (User user : users.values()) {
                    pw.println(user.username + "|" + user.password);
                }
            }
        } catch (IOException e) {
            log("Error saving users: " + e.getMessage());
        }
    }

    private void loadMailboxes() {
        File dir = new File(DATA_DIR);
        if (dir.exists()) {
            for (String username : users.keySet()) {
                File mailFile = new File(dir, username + "_mail.txt");
                if (mailFile.exists()) {
                    try (BufferedReader br = new BufferedReader(new FileReader(mailFile))) {
                        String line;
                        Message msg = null;
                        StringBuilder body = new StringBuilder();

                        while ((line = br.readLine()) != null) {
                            if (line.startsWith("MSG:")) {
                                if (msg != null) {
                                    msg.body = body.toString();
                                    mailboxes.get(username).add(msg);
                                }
                                String[] parts = line.substring(4).split("\\|");
                                msg = new Message();
                                msg.id = Integer.parseInt(parts[0]);
                                msg.from = parts[1];
                                msg.to = parts[2];
                                msg.subject = parts[3];
                                msg.timestamp = Long.parseLong(parts[4]);
                                msg.isArchived = parts.length > 5 && Boolean.parseBoolean(parts[5]);
                                msg.archivedTime = parts.length > 6 ? Long.parseLong(parts[6]) : 0;
                                body = new StringBuilder();
                                messageIdCounter.set(Math.max(messageIdCounter.get(), msg.id + 1));
                            } else if (msg != null) {
                                body.append(line).append("\n");
                            }
                        }
                        if (msg != null) {
                            msg.body = body.toString();
                            mailboxes.get(username).add(msg);
                        }
                    } catch (IOException e) {
                        log("Error loading mailbox for " + username + ": " + e.getMessage());
                    }
                }
            }
            log("Loaded mailboxes");
        }
    }

    private void saveMailbox(String username) {
        try {
            new File(DATA_DIR).mkdirs();
            try (PrintWriter pw = new PrintWriter(new FileWriter(DATA_DIR + "/" + username + "_mail.txt"))) {
                List<Message> msgs = mailboxes.get(username);
                if (msgs != null) {
                    for (Message msg : msgs) {
                        pw.println("MSG:" + msg.id + "|" + msg.from + "|" + msg.to + "|" +
                                msg.subject + "|" + msg.timestamp + "|" + msg.isArchived + "|" + msg.archivedTime);
                        pw.println(msg.body);
                    }
                }
            }
        } catch (IOException e) {
            log("Error saving mailbox: " + e.getMessage());
        }
    }

    class ClientHandler implements Runnable {
        private Socket socket;
        private BufferedReader in;  // Reads client commands
        private PrintWriter out;  // Sends responses to client
        private String username; // UDP notifier (optional)
        private DatagramSocket udpSocket;
        private InetAddress clientAddr;
        private int clientUdpPort; // Client port for UDP notifications

        public ClientHandler(Socket socket) {
            this.socket = socket;
        }

        @Override
        public void run() {
            try {
                in = new BufferedReader(new InputStreamReader(socket.getInputStream()));
                out = new PrintWriter(socket.getOutputStream(), true);

                String line;
                while ((line = in.readLine()) != null) {
                    handleCommand(line);
                }
            } catch (IOException e) {
                if (running) {
                    log("Client handler error: " + e.getMessage());
                }
            } finally {
                cleanup();
            }
        }

        private void handleCommand(String command) {
            String[] parts = command.split(" ", 2);
            String cmd = parts[0];

            try {
                switch (cmd) {
                    case "HELO":
                        handleHelo(parts.length > 1 ? parts[1] : "");
                        break;
                    case "AUTH":
                        handleAuth(parts.length > 1 ? parts[1] : "");
                        break;
                    case "SETSTAT":
                        handleSetStatus(parts.length > 1 ? parts[1] : "");
                        break;
                    case "WHO":
                        handleWho();
                        break;
                    case "LIST":
                        handleList(parts.length > 1 ? parts[1] : "ALL");
                        break;
                    case "RETR":
                        handleRetrieve(parts.length > 1 ? parts[1] : "");
                        break;
                    case "SEND":
                        handleSend();
                        break;
                    case "DELE":
                        handleDelete(parts.length > 1 ? parts[1] : "");
                        break;
                    case "RESTORE":
                        handleRestore(parts.length > 1 ? parts[1] : "");
                        break;
                    case "STAT":
                        handleStat();
                        break;
                    case "QUIT":
                        out.println("221 BYE");
                        cleanup();
                        break;
                    default:
                        out.println("500 UNKNOWN COMMAND");
                }
            } catch (Exception e) {
                out.println("500 ERROR: " + e.getMessage());
                log("Command error: " + e.getMessage());
            }
        }

        private void handleHelo(String params) {
            String[] parts = params.split(" ");
            username = parts[0];

            if (parts.length > 1 && parts[1].startsWith("UDP:")) {
                clientUdpPort = Integer.parseInt(parts[1].substring(4));
                clientAddr = socket.getInetAddress();
                try {
                    udpSocket = new DatagramSocket();
                    log("UDP notifier initialized on <port>");
                } catch (SocketException e) {
                    log("UDP socket error: " + e.getMessage());
                }
            }

            out.println("250 READY");
        }

        private void handleAuth(String params) {
            String[] parts = params.split(" ");
            if (parts.length < 2) {
                out.println("535 AUTH FAILED");
                return;
            }

            String user = parts[0];
            String pass = parts[1];

            User u = users.get(user);
            if (u != null && u.password.equals(pass)) {
                username = user;
                u.status = "Active";  // Start as Active
                u.ip = socket.getInetAddress().getHostAddress();
                u.lastSeen = System.currentTimeMillis();
                u.lastLogin = System.currentTimeMillis();
                activeClients.put(username, this);
                out.println("235 OK " + u.lastLogin);
                log("Auth success: " + username);
                refreshOnlineUsersTable();
            } else {
                out.println("535 AUTH FAILED");
                log("Failed auth attempt: " + user);
            }
        }

        private void handleSetStatus(String status) {
            if (username != null && users.containsKey(username)) {
                users.get(username).status = status;
                users.get(username).lastSeen = System.currentTimeMillis();
                out.println("250 OK");
                log(username + " status: " + status);
                refreshOnlineUsersTable();
            } else {
                out.println("500 NOT AUTHENTICATED");
            }
        }

        private void handleWho() {
            List<User> onlineUsers = new ArrayList<>();
            for (Map.Entry<String, ClientHandler> entry : activeClients.entrySet()) {
                User u = users.get(entry.getKey());
                if (u != null) {
                    onlineUsers.add(u);
                }
            }

            out.println("212 " + onlineUsers.size());
            for (User u : onlineUsers) {
                out.println("212U " + u.username + " " + u.status + " " + u.ip + " " + u.lastSeen);
            }
            out.println("212 END");
        }

        private void handleList(String filter) {
            if (username == null) {
                out.println("500 NOT AUTHENTICATED");
                return;
            }

            List<Message> msgs = mailboxes.get(username);
            if (msgs == null) {
                out.println("213 END");
                return;
            }

            for (Message msg : msgs) {
                // Show messages where user is sender OR recipient
                boolean isInvolved = msg.to.contains(username) || msg.from.equals(username);

                if (isInvolved) {
                    boolean shouldList = filter.equals("ALL") ||
                            (filter.equals("UNREAD") && !msg.isRead);

                    // For LIST ALL, show all messages (archived and non-archived)
                    // Client will filter based on what they need
                    if (shouldList) {
                        out.println("213 " + msg.id + " " + msg.from + " " +
                                msg.body.length() + " " + msg.timestamp + " " + msg.isArchived);
                    }
                }
            }
            out.println("213 END");
        }

        private void handleRetrieve(String msgIdStr) {
            if (username == null) {
                out.println("500 NOT AUTHENTICATED");
                return;
            }

            try {
                int msgId = Integer.parseInt(msgIdStr);
                List<Message> msgs = mailboxes.get(username);

                // Find message where user is either sender or recipient
                Message msg = null;
                for (Message m : msgs) {
                    if (m.id == msgId && (m.to.contains(username) || m.from.equals(username))) {
                        msg = m;
                        break;
                    }
                }

                if (msg != null) {
                    // Mark as read only if user is recipient
                    if (msg.to.contains(username)) {
                        msg.isRead = true;
                    }

                    out.println("214 FROM:" + msg.from + " TO:" + msg.to + " SUBJ:" + msg.subject +
                            " TIME:" + msg.timestamp + " ARCHIVED:" + msg.isArchived);
                    out.println("214 BODYLEN " + msg.body.length());
                    out.println("214 BODY");
                    out.print(msg.body);
                    out.flush();
                    out.println(); // Newline after body
                    out.println("214 END");
                    saveMailbox(username);
                    log("Retrieved message " + msgId + " for " + username);
                } else {
                    out.println("500 MESSAGE NOT FOUND");
                    log("Message " + msgId + " not found for " + username);
                }
            } catch (NumberFormatException e) {
                out.println("500 INVALID MESSAGE ID");
            }
        }

        private void handleSend() throws IOException {
            out.println("354 FROM? TO? SUBJECT? BODYLEN?");
            String header = in.readLine();

            String from = extractField(header, "FROM:");
            String to = extractField(header, "TO:");
            String subject = extractField(header, "SUBJ:");
            int bodyLen = Integer.parseInt(extractField(header, "BODYLEN:"));

            if (bodyLen > MAX_MESSAGE_SIZE) {
                out.println("500 MESSAGE TOO LARGE");
                return;
            }

            out.println("354 BODY");

            char[] buffer = new char[bodyLen];
            in.read(buffer, 0, bodyLen);
            String body = new String(buffer);

            Message msg = new Message();
            msg.id = messageIdCounter.getAndIncrement();
            msg.from = from;
            msg.to = to;
            msg.subject = subject;
            msg.body = body;
            msg.timestamp = System.currentTimeMillis();

            // Add to sender's sent folder
            if (!mailboxes.containsKey(from)) {
                mailboxes.put(from, new ArrayList<>());
            }
            mailboxes.get(from).add(msg);
            saveMailbox(from);

            // Add to recipients' inboxes
            String[] recipients = to.split(",");
            for (String recipient : recipients) {
                recipient = recipient.trim();
                if (mailboxes.containsKey(recipient)) {
                    mailboxes.get(recipient).add(msg);
                    saveMailbox(recipient);

                    // Send UDP notification
                    ClientHandler recipientHandler = activeClients.get(recipient);
                    if (recipientHandler != null && recipientHandler.udpSocket != null) {
                        sendUdpNotification(recipientHandler, recipient);
                    }
                }
            }

            out.println("250 MSGID " + msg.id);
            log("Message sent: " + from + " -> " + to + " (ID: " + msg.id + ")");
        }

        private void sendUdpNotification(ClientHandler handler, String recipient) {
            try {
                long unreadCount = mailboxes.get(recipient).stream()
                        .filter(m -> !m.isRead && m.to.contains(recipient) && !m.isArchived)
                        .count();

                String notification = "NOTIFY NEWMAIL " + recipient + " " + unreadCount;
                byte[] data = notification.getBytes();
                DatagramPacket packet = new DatagramPacket(data, data.length,
                        handler.clientAddr, handler.clientUdpPort);
                handler.udpSocket.send(packet);
            } catch (IOException e) {
                log("UDP notification error: " + e.getMessage());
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

        private void handleDelete(String msgIdStr) {
            if (username == null) {
                out.println("500 NOT AUTHENTICATED");
                return;
            }

            try {
                int msgId = Integer.parseInt(msgIdStr);
                List<Message> msgs = mailboxes.get(username);
                Message msg = msgs.stream()
                        .filter(m -> m.id == msgId)
                        .findFirst()
                        .orElse(null);

                if (msg != null) {
                    msg.isArchived = true;
                    msg.archivedTime = System.currentTimeMillis(); // Record WHEN archived
                    saveMailbox(username);
                    out.println("250 OK");
                    log(username + " archived message " + msgId + " at " +
                            new SimpleDateFormat("HH:mm:ss").format(new Date(msg.archivedTime)));
                } else {
                    out.println("500 MESSAGE NOT FOUND");
                }
            } catch (NumberFormatException e) {
                out.println("500 INVALID MESSAGE ID");
            }
        }

        private void handleRestore(String msgIdStr) {
            if (username == null) {
                out.println("500 NOT AUTHENTICATED");
                return;
            }

            try {
                int msgId = Integer.parseInt(msgIdStr);
                List<Message> msgs = mailboxes.get(username);
                Message msg = msgs.stream()
                        .filter(m -> m.id == msgId)
                        .findFirst()
                        .orElse(null);

                if (msg != null) {
                    msg.isArchived = false;
                    msg.archivedTime = 0;
                    saveMailbox(username);
                    out.println("250 OK");
                    log(username + " restored message " + msgId);
                } else {
                    out.println("500 MESSAGE NOT FOUND");
                }
            } catch (NumberFormatException e) {
                out.println("500 INVALID MESSAGE ID");
            }
        }

        private void handleStat() {
            if (username == null) {
                out.println("500 NOT AUTHENTICATED");
                return;
            }

            List<Message> msgs = mailboxes.get(username);
            long unread = msgs.stream()
                    .filter(m -> !m.isRead && m.to.contains(username) && !m.isArchived)
                    .count();
            long totalSize = msgs.stream()
                    .filter(m -> !m.isArchived)
                    .mapToLong(m -> m.body.length())
                    .sum();

            out.println("211 M:" + unread + " S:" + totalSize + " U:" + activeClients.size());
        }

        void cleanup() {
            try {
                if (username != null) {
                    activeClients.remove(username);
                    User u = users.get(username);
                    if (u != null) {
                        u.status = "Offline";
                        u.lastSeen = System.currentTimeMillis();
                    }
                    log("User disconnected: " + username);
                    refreshOnlineUsersTable();
                }
                if (udpSocket != null) udpSocket.close();
                if (socket != null && !socket.isClosed()) socket.close();
            } catch (IOException e) {
                log("Cleanup error: " + e.getMessage());
            }
        }
    }

    static class User {
        String username;
        String password;
        String status = "Offline";
        String ip = "";
        long lastSeen = 0;
        long lastLogin = 0;

        User(String username, String password) {
            this.username = username;
            this.password = password;
        }
    }

    static class Message {
        int id;
        String from;
        String to;
        String subject;
        String body;
        long timestamp;
        boolean isRead = false;
        boolean isArchived = false;
        long archivedTime = 0;
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> new MailLiteServer());
    }
}