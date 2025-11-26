import javax.swing.*;
import javax.swing.border.Border;
import javax.swing.border.CompoundBorder;
import javax.swing.border.EmptyBorder;
import javax.swing.plaf.basic.BasicButtonUI;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.io.*;
import java.net.*;
import java.util.*;
import java.util.List;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.nio.charset.StandardCharsets;
import javax.swing.JPasswordField;



public class ChatClient {

    private BufferedReader in;
    private PrintWriter out;
    private Socket socket;

    private JFrame frame = new JFrame("💬 Room Chat");
    private JTextArea chatArea = new JTextArea();
    private JTextField topField = new JTextField();      // Barre de recherche
    private JTextField bottomField = new JTextField();   // Barre d’envoi pour MP
    private DefaultListModel<String> discussionModel = new DefaultListModel<>();
    private JList<String> discussionList = new JList<>(discussionModel);
    private Map<String, List<String>> history = new HashMap<>();
    private Map<String, Set<String>> groupMembers = new HashMap<>();
    private String username = "";
    private String currentTarget = "";
    private Set<String> unreadTargets = new HashSet<>();

    // Dark Messenger-like palette
    // Palette 3 — Discord-like
    private static final Color COLOR_ACCENT = new Color(0x5865F2); // Violet principal
    private static final Color COLOR_ACCENT_HOVER = new Color(0x4F59D8);
    private static final Color COLOR_BG = new Color(0x23272A); // Fond sombre
    private static final Color COLOR_PANEL = new Color(0x2C2F33); // Panneau latéral
    private static final Color COLOR_PANEL_ALT = new Color(0x3A3F47); // Panel sélectionné / footer
    private static final Color COLOR_TEXT_DARK = new Color(0xFFFFFF); // Texte principal
    private static final Color COLOR_TEXT_MUTED = new Color(0x99AAB5); // Texte secondaire
    private static final Color COLOR_BORDER = new Color(0x5865F2, true);
    private static final Color COLOR_GRADIENT_START = COLOR_ACCENT;
    private static final Color COLOR_GRADIENT_END = COLOR_ACCENT_HOVER;

    // Modern UI font
    private static final Font UI_FONT = new Font("Segoe UI", Font.PLAIN, 13);

    public ChatClient(String serverAddress) throws IOException {
        try {
            UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
        } catch (Exception ignored) {
        }
        UIManager.put("OptionPane.background", COLOR_PANEL);
        UIManager.put("Panel.background", COLOR_PANEL);
        UIManager.put("OptionPane.messageForeground", COLOR_TEXT_DARK);
        UIManager.put("OptionPane.messageFont", new Font("SansSerif", Font.PLAIN, 13));
        // Apply a modern, native-looking UI font to common components
        UIManager.put("Label.font", UI_FONT);
        UIManager.put("Button.font", UI_FONT);
        UIManager.put("TextField.font", UI_FONT);
        UIManager.put("TextArea.font", UI_FONT);

        socket = new Socket(serverAddress, 1234);
        in = new BufferedReader(new InputStreamReader(socket.getInputStream()));
        out = new PrintWriter(socket.getOutputStream(), true);

        // --- Interface ---
        chatArea.setEditable(false);
        chatArea.setFont(new Font("SansSerif", Font.PLAIN, 14));
        chatArea.setForeground(COLOR_TEXT_DARK);
        chatArea.setBackground(COLOR_PANEL);
        chatArea.setLineWrap(true);
        chatArea.setWrapStyleWord(true);
        chatArea.setMargin(new Insets(12, 14, 12, 14));
        topField.setFont(new Font("SansSerif", Font.PLAIN, 14));
        topField.setToolTipText("Rechercher vos amis en ligne");
        bottomField.setFont(new Font("SansSerif", Font.PLAIN, 14));
        bottomField.setToolTipText("Entrée → envoyer un MP au destinataire sélectionné");
        styleTextField(topField);
        styleTextField(bottomField);
        discussionList.setSelectionMode(ListSelectionModel.MULTIPLE_INTERVAL_SELECTION);
        discussionList.setFixedCellHeight(28);
        discussionList.setBackground(COLOR_PANEL);
        discussionList.setForeground(COLOR_TEXT_DARK);
        discussionList.setBorder(new EmptyBorder(0, 0, 0, 0));
        discussionList.setCellRenderer(new DarkConversationCellRenderer());

        // --- Choix discussion ---
        discussionList.addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) {
                List<String> values = discussionList.getSelectedValuesList();
                if (values == null || values.isEmpty()) {
                    return;
                }
                if (values.size() == 1) {
                    currentTarget = values.get(0);
                    showHistory(currentTarget);
                }
            }
        });

        // --- Top Buttons ---
        JButton searchBtn = createPillButton("Rechercher", COLOR_ACCENT, Color.WHITE);
        JButton castBtn = createPillButton("Cast", COLOR_ACCENT, Color.WHITE);
        JButton groupBtn = createGhostButton("Groupes");
        JButton helpBtn = createGhostButton("Aide");

        searchBtn.addActionListener(e -> performSearch());
        topField.addActionListener(e -> performSearch());
        castBtn.addActionListener(e -> showCastDialog());
        groupBtn.addActionListener(e -> openGroupMenu());
        helpBtn.addActionListener(e -> showHelp());
        bottomField.addActionListener(e -> sendMessage());

        // Login / Register flow (local file storage)
        username = showLoginDialog();
        if (username == null) {
            try { socket.close(); } catch (IOException ignored) {}
            return;
        }
        out.println(username);

        JLabel profileLabel = new JLabel(username);
        profileLabel.setFont(UI_FONT.deriveFont(Font.BOLD, 18f));
        profileLabel.setForeground(COLOR_TEXT_DARK);
        JLabel statusLabel = new JLabel("En ligne");
        statusLabel.setFont(UI_FONT);
        statusLabel.setForeground(COLOR_TEXT_MUTED);

        // --- Conteneur top vertical ---
        JPanel topContainer = new JPanel();
        topContainer.setLayout(new BoxLayout(topContainer, BoxLayout.Y_AXIS));
        topContainer.setBackground(COLOR_BG);
        topContainer.setBorder(new EmptyBorder(12, 16, 6, 16));

        GradientPanel headerPanel = new GradientPanel();
        headerPanel.setLayout(new BorderLayout(16, 0));
        headerPanel.setBorder(new EmptyBorder(18, 22, 18, 22));

        JPanel identityPanel = new JPanel();
        identityPanel.setOpaque(false);
        identityPanel.setLayout(new BoxLayout(identityPanel, BoxLayout.Y_AXIS));
        JLabel avatar = createAvatar("💬");
        avatar.setAlignmentX(Component.LEFT_ALIGNMENT);
        profileLabel.setAlignmentX(Component.LEFT_ALIGNMENT);
        statusLabel.setAlignmentX(Component.LEFT_ALIGNMENT);
        identityPanel.add(avatar);
        identityPanel.add(Box.createVerticalStrut(6));
        identityPanel.add(profileLabel);
        identityPanel.add(statusLabel);

        // Header: identity left, search centered, buttons right (Messenger-like)
        JPanel headerButtons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 0));
        headerButtons.setOpaque(false);
        headerButtons.add(groupBtn);
        headerButtons.add(helpBtn);
        headerButtons.add(castBtn);

        // Search wrapper (center) — Discord-like search
        JPanel searchWrapper = new JPanel(new BorderLayout(8, 0));
        searchWrapper.setBackground(COLOR_PANEL);
        searchWrapper.setBorder(new CompoundBorder(
            new RoundedBorder(6, new Color(153,170,181,77)),
            new EmptyBorder(6, 10, 6, 10)
        ));
        JLabel searchIcon = new JLabel("🔍");
        searchIcon.setFont(new Font("SansSerif", Font.PLAIN, 16));
        searchIcon.setForeground(COLOR_ACCENT);
        searchWrapper.add(searchIcon, BorderLayout.WEST);

        // Configure search field appearance and placeholder
        topField.setOpaque(true);
        topField.setBackground(COLOR_PANEL);
        topField.setPreferredSize(new Dimension(0, 36));
        topField.setBorder(new EmptyBorder(0, 6, 0, 6));

        final String SEARCH_PLACEHOLDER = "Rechercher...";
        topField.setText(SEARCH_PLACEHOLDER);
        topField.setForeground(COLOR_TEXT_MUTED);

        topField.addFocusListener(new java.awt.event.FocusAdapter() {
            @Override
            public void focusGained(java.awt.event.FocusEvent e) {
                if (topField.getText().equals(SEARCH_PLACEHOLDER)) {
                    topField.setText("");
                    topField.setForeground(COLOR_TEXT_DARK);
                }
                searchWrapper.setBorder(new CompoundBorder(new RoundedBorder(6, COLOR_ACCENT), new EmptyBorder(6, 10, 6, 10)));
            }

            @Override
            public void focusLost(java.awt.event.FocusEvent e) {
                if (topField.getText().trim().isEmpty()) {
                    topField.setText(SEARCH_PLACEHOLDER);
                    topField.setForeground(COLOR_TEXT_MUTED);
                }
                searchWrapper.setBorder(new CompoundBorder(new RoundedBorder(6, new Color(153,170,181,77)), new EmptyBorder(6, 10, 6, 10)));
            }
        });

        searchWrapper.add(topField, BorderLayout.CENTER);
        // compact search button as small icon-like pill
        JButton smallSearch = createPillButton("🔎", COLOR_ACCENT, COLOR_TEXT_DARK);
        smallSearch.setPreferredSize(new Dimension(38, 36));
        smallSearch.setBackground(new Color(0,0,0,0));
        smallSearch.setBorder(BorderFactory.createEmptyBorder());
        searchWrapper.add(smallSearch, BorderLayout.EAST);

        headerPanel.add(identityPanel, BorderLayout.WEST);
        headerPanel.add(searchWrapper, BorderLayout.CENTER);
        headerPanel.add(headerButtons, BorderLayout.EAST);

        topContainer.add(headerPanel);
        frame.add(topContainer, BorderLayout.NORTH);

        // --- Liste discussions à gauche ---
        JScrollPane discussionScroll = new JScrollPane(discussionList);
        discussionScroll.setPreferredSize(new Dimension(260, 0));
        discussionScroll.setBorder(new CompoundBorder(
                new RoundedBorder(24, COLOR_BORDER),
                new EmptyBorder(8, 4, 8, 4)
        ));
        discussionScroll.setBackground(COLOR_PANEL);
        discussionScroll.getViewport().setBackground(COLOR_PANEL);
        JPanel listPanel = new JPanel(new BorderLayout());
        listPanel.setBackground(COLOR_BG);
        listPanel.setBorder(new EmptyBorder(0, 16, 16, 12));
        JPanel listHeader = new JPanel(new BorderLayout());
        listHeader.setOpaque(false);
        listHeader.setBorder(new EmptyBorder(0, 0, 12, 0));
        JLabel listTitle = new JLabel("Conversations");
        listTitle.setFont(new Font("SansSerif", Font.BOLD, 16));
        listTitle.setForeground(COLOR_TEXT_DARK);
        listHeader.add(listTitle, BorderLayout.WEST);
        listPanel.add(listHeader, BorderLayout.NORTH);
        listPanel.add(discussionScroll, BorderLayout.CENTER);
        frame.add(listPanel, BorderLayout.WEST);

        // --- Chat central + barre d’envoi ---
        JPanel centerPanel = new JPanel(new BorderLayout());
        centerPanel.setOpaque(false);
        centerPanel.setBorder(new EmptyBorder(16, 0, 16, 16));
        JScrollPane chatScroll = new JScrollPane(chatArea);
        chatScroll.setBorder(new EmptyBorder(0, 0, 0, 0));
        chatScroll.getViewport().setBackground(COLOR_PANEL);
        JPanel chatCard = new JPanel(new BorderLayout());
        chatCard.setBackground(COLOR_PANEL);
        chatCard.setBorder(new CompoundBorder(
            new RoundedBorder(20, COLOR_BORDER),
            new EmptyBorder(12, 12, 12, 12)
        ));
        chatCard.add(chatScroll, BorderLayout.CENTER);

        JPanel bottomPanel = new JPanel(new BorderLayout(8, 0));
        bottomPanel.setOpaque(true);
        bottomPanel.setBackground(COLOR_PANEL);
        bottomPanel.setBorder(new EmptyBorder(12, 12, 12, 12));
        bottomField.setPreferredSize(new Dimension(0, 44));
        bottomField.setBorder(new CompoundBorder(
            new RoundedBorder(22, COLOR_BORDER),
            new EmptyBorder(8, 12, 8, 12)
        ));
        bottomField.setBackground(new Color(0x3A3C40));
        bottomField.setForeground(COLOR_TEXT_DARK);
        JButton sendBottomBtn = createPillButton("→", COLOR_ACCENT, Color.WHITE);
        sendBottomBtn.setPreferredSize(new Dimension(44, 44));
        sendBottomBtn.addActionListener(e -> sendMessage());
        bottomPanel.add(bottomField, BorderLayout.CENTER);
        bottomPanel.add(sendBottomBtn, BorderLayout.EAST);

        chatCard.add(bottomPanel, BorderLayout.SOUTH);
        centerPanel.add(chatCard, BorderLayout.CENTER);
        frame.add(centerPanel, BorderLayout.CENTER);

        // --- Frame ---
        frame.getContentPane().setBackground(COLOR_BG);
        frame.setBackground(COLOR_BG);
        frame.setSize(950, 580);
        frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        frame.addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                try {
                    if (out != null) out.close();
                    if (in != null) in.close();
                    if (socket != null && !socket.isClosed()) socket.close();
                } catch (IOException ignored) {
                }
            }
        });
        frame.setVisible(true);

        // --- Thread réception messages ---
        new Thread(() -> {
            try {
                String line;
                while ((line = in.readLine()) != null) {
                    if (line.equals("REFUSED")) {
                        JOptionPane.showMessageDialog(frame, "Nom déjà utilisé. Veuillez réessayer.");
                        System.exit(0);
                    } else if (line.startsWith("LIST:")) {
                        updateDiscussions(line.substring(5));
                    } else if (line.startsWith("GROUPSYNC:")) {
                        processGroupSync(line.substring(10));
                    } else {
                        String source = detectSource(line);
                        addToHistory(source, line);
                        if (source.equals(currentTarget)) {
                            chatArea.append(formatMessage(line) + "\n");
                        } else {
                            highlightDiscussion(source);
                        }
                    }
                }
            } catch (IOException e) {
                chatArea.append("❌ Connexion perdue.\n");
            }
        }).start();
    }

    private JButton createPillButton(String text, Color bgColor, Color fgColor) {
        JButton button = new JButton(text);
        button.setFocusPainted(false);
        button.setUI(new BasicButtonUI());
        button.setContentAreaFilled(false);
        button.setBorderPainted(false);
        button.setForeground(fgColor);
        button.setBackground(bgColor);
        button.setFont(UI_FONT.deriveFont(Font.BOLD, 13f));
        button.setBorder(new CompoundBorder(
            new RoundedBorder(8, new Color(bgColor.getRed(), bgColor.getGreen(), bgColor.getBlue(), 90)),
            new EmptyBorder(10, 18, 10, 18)
        ));
        button.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        button.setOpaque(true);
        final Color baseColor = bgColor;
        final Color hoverColor = lightenColor(bgColor, 0.12f);
        final Color pressedColor = darkenColor(bgColor, 0.12f);
        button.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseEntered(MouseEvent e) {
                button.setBackground(hoverColor);
            }

            @Override
            public void mouseExited(MouseEvent e) {
                button.setBackground(baseColor);
            }

            @Override
            public void mousePressed(MouseEvent e) {
                button.setBackground(pressedColor);
            }

            @Override
            public void mouseReleased(MouseEvent e) {
                if (button.contains(e.getPoint())) {
                    button.setBackground(hoverColor);
                } else {
                    button.setBackground(baseColor);
                }
            }
        });
        return button;
    }

    private JButton createGhostButton(String text) {
        JButton button = new JButton(text);
        button.setFocusPainted(false);
        button.setContentAreaFilled(false);
        button.setForeground(Color.WHITE);
        button.setFont(UI_FONT);
        button.setBorder(new CompoundBorder(
            new RoundedBorder(16, new Color(255, 255, 255, 90)),
            new EmptyBorder(8, 16, 8, 16)
        ));
        button.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        button.setOpaque(false);
        button.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseEntered(MouseEvent e) {
                button.setContentAreaFilled(true);
                button.setOpaque(true);
                button.setBackground(new Color(255, 255, 255, 40));
            }

            @Override
            public void mouseExited(MouseEvent e) {
                button.setContentAreaFilled(false);
                button.setOpaque(false);
                button.setBackground(new Color(0, 0, 0, 0));
            }

            @Override
            public void mousePressed(MouseEvent e) {
                button.setContentAreaFilled(true);
                button.setBackground(new Color(255, 255, 255, 70));
            }

            @Override
            public void mouseReleased(MouseEvent e) {
                if (!button.contains(e.getPoint())) {
                    button.setContentAreaFilled(false);
                    button.setOpaque(false);
                } else {
                    button.setContentAreaFilled(true);
                    button.setOpaque(true);
                    button.setBackground(new Color(255, 255, 255, 40));
                }
            }
        });
        return button;
    }

    // Secondary outlined button (violet border + text)
    private JButton createSecondaryButton(String text) {
        JButton button = new JButton(text);
        button.setFocusPainted(false);
        button.setContentAreaFilled(false);
        button.setForeground(COLOR_ACCENT);
        button.setFont(UI_FONT);
        button.setBorder(new CompoundBorder(
                new RoundedBorder(8, COLOR_ACCENT),
                new EmptyBorder(10, 18, 10, 18)
        ));
        button.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        button.setOpaque(false);
        button.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseEntered(MouseEvent e) {
                button.setContentAreaFilled(true);
                button.setBackground(new Color(88,101,242,25));
            }

            @Override
            public void mouseExited(MouseEvent e) {
                button.setContentAreaFilled(false);
                button.setBackground(new Color(0,0,0,0));
            }
        });
        return button;
    }

    // Create a rounded avatar label for a modern look
    private JLabel createAvatar(String text) {
        JLabel a = new JLabel(text, SwingConstants.CENTER);
        a.setOpaque(true);
        a.setPreferredSize(new Dimension(48, 48));
        a.setFont(UI_FONT.deriveFont(Font.PLAIN, 22f));
        a.setForeground(Color.WHITE);
        a.setBackground(COLOR_ACCENT);
        a.setBorder(new CompoundBorder(new RoundedBorder(48, new Color(0,0,0,30)), new EmptyBorder(6,6,6,6)));
        return a;
    }

    private void styleTextField(JTextField field) {
        field.setForeground(COLOR_TEXT_DARK);
        field.setCaretColor(COLOR_ACCENT);
        field.setBackground(COLOR_PANEL);
        field.setBorder(new CompoundBorder(
                new RoundedBorder(22, COLOR_BORDER),
                new EmptyBorder(8, 12, 8, 12)
        ));
    }

    private Color lightenColor(Color color, float fraction) {
        fraction = Math.min(1f, Math.max(0f, fraction));
        int red = color.getRed() + Math.round((255 - color.getRed()) * fraction);
        int green = color.getGreen() + Math.round((255 - color.getGreen()) * fraction);
        int blue = color.getBlue() + Math.round((255 - color.getBlue()) * fraction);
        return new Color(red, green, blue, color.getAlpha());
    }

    private Color darkenColor(Color color, float fraction) {
        fraction = Math.min(1f, Math.max(0f, fraction));
        int red = Math.round(color.getRed() * (1 - fraction));
        int green = Math.round(color.getGreen() * (1 - fraction));
        int blue = Math.round(color.getBlue() * (1 - fraction));
        return new Color(red, green, blue, color.getAlpha());
    }

    // --- Local registration / login helpers ---
    private String showLoginDialog() {
        while (true) {
            JPanel p = new JPanel(new BorderLayout(10, 10));
            p.setBackground(COLOR_BG);
            JPanel fields = new JPanel(new GridLayout(2, 2, 8, 8));
            fields.setBackground(COLOR_PANEL);
            JTextField u = new JTextField();
            JPasswordField pwd = new JPasswordField();
            styleTextField(u);
            styleTextField(pwd);
            JLabel userL = new JLabel("Nom d'utilisateur:"); userL.setForeground(COLOR_TEXT_MUTED);
            JLabel passL = new JLabel("Mot de passe:"); passL.setForeground(COLOR_TEXT_MUTED);
            fields.add(userL); fields.add(u);
            fields.add(passL); fields.add(pwd);
            p.add(fields, BorderLayout.CENTER);

            // Buttons panel with primary and secondary buttons
            JPanel btns = new JPanel(new FlowLayout(FlowLayout.CENTER, 12, 8));
            btns.setBackground(COLOR_BG);
            JButton loginBtn = createPillButton("Se connecter", COLOR_ACCENT, COLOR_TEXT_DARK);
            JButton regBtn = createSecondaryButton("S'inscrire");
            btns.add(loginBtn);
            btns.add(regBtn);
            p.add(btns, BorderLayout.SOUTH);

            // Show dialog
            JDialog dialog = new JDialog(frame, "Connexion / Inscription", true);
            dialog.getContentPane().setBackground(COLOR_BG);
            dialog.getContentPane().add(p);
            dialog.pack();
            dialog.setResizable(false);
            dialog.setLocationRelativeTo(frame);

            final boolean[] result = {false};
            loginBtn.addActionListener(e -> {
                String user = u.getText().trim();
                char[] pass = pwd.getPassword();
                if (user.isEmpty()) { JOptionPane.showMessageDialog(dialog, "Nom d'utilisateur requis.", "Erreur", JOptionPane.WARNING_MESSAGE); return; }
                if (verifyLocalCredentials(user, pass)) {
                    result[0] = true;
                    dialog.dispose();
                } else {
                    int r = JOptionPane.showConfirmDialog(dialog, "Utilisateur introuvable ou mot de passe incorrect. Voulez-vous vous inscrire ?", "Échec", JOptionPane.YES_NO_OPTION);
                    if (r == JOptionPane.YES_OPTION) {
                        boolean ok = showRegistrationDialog();
                        if (ok) JOptionPane.showMessageDialog(dialog, "Inscription réussie. Réessayez de vous connecter.");
                    }
                }
            });

            regBtn.addActionListener(e -> {
                boolean ok = showRegistrationDialog();
                if (ok) JOptionPane.showMessageDialog(dialog, "Inscription réussie. Vous pouvez maintenant vous connecter.");
            });

            dialog.setVisible(true);
            if (result[0]) return u.getText().trim();
            int cancel = JOptionPane.showConfirmDialog(frame, "Voulez-vous annuler ?", "Quitter", JOptionPane.YES_NO_OPTION);
            if (cancel == JOptionPane.YES_OPTION) return null;
        }
    }

    private boolean showRegistrationDialog() {
        JPanel p = new JPanel(new BorderLayout(8,8));
        p.setBackground(COLOR_BG);
        JPanel fields = new JPanel(new GridLayout(3,2,6,6));
        fields.setBackground(COLOR_PANEL);
        JTextField u = new JTextField();
        JPasswordField p1 = new JPasswordField();
        JPasswordField p2 = new JPasswordField();
        styleTextField(u); styleTextField(p1); styleTextField(p2);
        JLabel l1 = new JLabel("Nom d'utilisateur:"); l1.setForeground(COLOR_TEXT_MUTED);
        JLabel l2 = new JLabel("Mot de passe:"); l2.setForeground(COLOR_TEXT_MUTED);
        JLabel l3 = new JLabel("Confirmer mot de passe:"); l3.setForeground(COLOR_TEXT_MUTED);
        fields.add(l1); fields.add(u);
        fields.add(l2); fields.add(p1);
        fields.add(l3); fields.add(p2);
        p.add(fields, BorderLayout.CENTER);
        int res = JOptionPane.showConfirmDialog(frame, p, "Inscription locale", JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
        if (res != JOptionPane.OK_OPTION) return false;
        String user = u.getText().trim();
        char[] pass1 = p1.getPassword();
        char[] pass2 = p2.getPassword();
        if (user.isEmpty() || pass1.length==0) { JOptionPane.showMessageDialog(frame, "Nom et mot de passe requis."); return false; }
        if (!Arrays.equals(pass1, pass2)) { JOptionPane.showMessageDialog(frame, "Les mots de passe ne correspondent pas."); return false; }
        synchronized (ChatClient.class) {
            if (localUserExists(user)) { JOptionPane.showMessageDialog(frame, "Nom déjà utilisé localement."); return false; }
            try { saveLocalUser(user, pass1); return true; } catch (IOException ex) { JOptionPane.showMessageDialog(frame, "Erreur lors de l'enregistrement local: " + ex.getMessage()); return false; }
        }
    }

    private File getLocalUserFile() {
        return new File("local_users.txt");
    }

    private boolean localUserExists(String user) {
        File f = getLocalUserFile();
        if (!f.exists()) return false;
        try (BufferedReader r = new BufferedReader(new FileReader(f))) {
            String line;
            while ((line = r.readLine()) != null) {
                String[] parts = line.split(":", 2);
                if (parts.length>0 && parts[0].equals(user)) return true;
            }
        } catch (IOException ignored) {}
        return false;
    }

    private void saveLocalUser(String user, char[] pass) throws IOException {
        String hash = hashPassword(pass);
        File f = getLocalUserFile();
        try (FileWriter fw = new FileWriter(f, true); BufferedWriter bw = new BufferedWriter(fw)) {
            bw.write(user + ":" + hash);
            bw.newLine();
            bw.flush();
        }
    }

    private boolean verifyLocalCredentials(String user, char[] pass) {
        File f = getLocalUserFile();
        if (!f.exists()) return false;
        String wanted = hashPassword(pass);
        try (BufferedReader r = new BufferedReader(new FileReader(f))) {
            String line;
            while ((line = r.readLine()) != null) {
                String[] parts = line.split(":", 2);
                if (parts.length==2 && parts[0].equals(user) && parts[1].equals(wanted)) return true;
            }
        } catch (IOException ignored) {}
        return false;
    }

    private String hashPassword(char[] pass) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] bytes = new String(pass).getBytes(StandardCharsets.UTF_8);
            byte[] digest = md.digest(bytes);
            return bytesToHex(digest);
        } catch (NoSuchAlgorithmException e) {
            return Integer.toString(Arrays.hashCode(pass));
        }
    }

    private static String bytesToHex(byte[] bytes) {
        StringBuilder sb = new StringBuilder(bytes.length * 2);
        for (byte b : bytes) sb.append(String.format("%02x", b & 0xff));
        return sb.toString();
    }

    // --- Envoi MP ---
    private void sendMessage() {
        String msg = bottomField.getText().trim();
        if (!msg.isEmpty() && currentTarget != null && !currentTarget.isEmpty()) {
            if (currentTarget.startsWith("Groupe:")) {
                out.println("GRPMSG:" + currentTarget.substring(7) + ":" + msg);
                addToHistory(currentTarget, "Moi: " + msg);
            } else {
                out.println("@" + currentTarget + ":" + msg);
                addToHistory(currentTarget, "Moi: " + msg);
            }
            bottomField.setText("");
            showHistory(currentTarget);
        }
    }

    // --- Cast Dialog (Broadcast / Multicast) ---
    private void showCastDialog() {
        String[] options = {"Broadcast", "Multicast", "Annuler"};
        int choice = JOptionPane.showOptionDialog(frame,
                "Choisissez le type d'envoi :",
                "Cast",
                JOptionPane.YES_NO_CANCEL_OPTION,
                JOptionPane.QUESTION_MESSAGE,
                null,
                options,
                options[0]);

        if (choice == 0) {
            // Broadcast
            performBroadcast();
        } else if (choice == 1) {
            // Multicast
            performMulticast();
        }
    }

    // --- Broadcast ---
    private void performBroadcast() {
        JTextField messageField = new JTextField(30);
        JPanel panel = new JPanel(new BorderLayout());
        panel.setBackground(COLOR_PANEL);
        panel.setBorder(new EmptyBorder(12, 12, 12, 12));
        JLabel prompt = new JLabel("Message à envoyer à tous les utilisateurs en ligne:");
        prompt.setForeground(COLOR_TEXT_MUTED);
        panel.add(prompt, BorderLayout.NORTH);
        styleTextField(messageField);
        panel.add(messageField, BorderLayout.CENTER);

        int result = JOptionPane.showConfirmDialog(frame, panel, "Broadcast", 
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
        
        if (result == JOptionPane.OK_OPTION) {
            String message = messageField.getText().trim();
            if (message.isEmpty()) {
                JOptionPane.showMessageDialog(frame, "Le message ne peut pas être vide.");
                return;
            }
            sendBroadcastAsPrivateMessages(message);
        }
    }

    // --- Multicast ---
    private void performMulticast() {
        // Obtenir la liste des utilisateurs en ligne (exclure les groupes et autres)
        List<String> onlineUsers = new ArrayList<>();
        for (int i = 0; i < discussionModel.getSize(); i++) {
            String item = discussionModel.getElementAt(i);
            if (!item.startsWith("Groupe:") && !item.equals("Broadcast") && 
                !item.startsWith("Multicast:") && !item.equals(username)) {
                onlineUsers.add(item);
            }
        }

        if (onlineUsers.isEmpty()) {
            JOptionPane.showMessageDialog(frame, "Aucun utilisateur en ligne.");
            return;
        }

        // Fenêtre de sélection des destinataires
        JCheckBox[] checkBoxes = new JCheckBox[onlineUsers.size()];
        for (int i = 0; i < onlineUsers.size(); i++) {
            checkBoxes[i] = new JCheckBox(onlineUsers.get(i));
        }

        JPanel selectionPanel = new JPanel();
        selectionPanel.setLayout(new BoxLayout(selectionPanel, BoxLayout.Y_AXIS));
        selectionPanel.setBackground(COLOR_PANEL);
        selectionPanel.setBorder(new EmptyBorder(12, 12, 12, 12));
        JLabel selectionLabel = new JLabel("Sélectionnez les destinataires:");
        selectionLabel.setAlignmentX(Component.LEFT_ALIGNMENT);
        selectionLabel.setForeground(COLOR_TEXT_MUTED);
        selectionPanel.add(selectionLabel);
        for (JCheckBox checkBox : checkBoxes) {
            checkBox.setBackground(COLOR_PANEL);
            checkBox.setForeground(COLOR_TEXT_DARK);
            checkBox.setFocusPainted(false);
            checkBox.setAlignmentX(Component.LEFT_ALIGNMENT);
            selectionPanel.add(checkBox);
        }

        JScrollPane scrollPane = new JScrollPane(selectionPanel);
        scrollPane.setPreferredSize(new Dimension(300, 200));
        scrollPane.getViewport().setBackground(COLOR_PANEL);
        scrollPane.setBorder(new CompoundBorder(
                new RoundedBorder(20, COLOR_BORDER),
                new EmptyBorder(6, 6, 6, 6)
        ));

        int result = JOptionPane.showConfirmDialog(frame, scrollPane, "Multicast - Sélection des destinataires",
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);

        if (result == JOptionPane.OK_OPTION) {
            List<String> selectedRecipients = new ArrayList<>();
            for (JCheckBox checkBox : checkBoxes) {
                if (checkBox.isSelected()) {
                    selectedRecipients.add(checkBox.getText());
                }
            }

            if (selectedRecipients.isEmpty()) {
                JOptionPane.showMessageDialog(frame, "Veuillez sélectionner au moins un destinataire.");
                return;
            }

            // Fenêtre de saisie du message
            JTextField messageField = new JTextField(30);
            JPanel messagePanel = new JPanel(new BorderLayout());
            messagePanel.setBackground(COLOR_PANEL);
            messagePanel.setBorder(new EmptyBorder(12, 12, 12, 12));
            JLabel messageLabel = new JLabel("Message à envoyer:");
            messageLabel.setForeground(COLOR_TEXT_MUTED);
            messagePanel.add(messageLabel, BorderLayout.NORTH);
            styleTextField(messageField);
            messagePanel.add(messageField, BorderLayout.CENTER);

            int msgResult = JOptionPane.showConfirmDialog(frame, messagePanel, "Multicast - Saisie du message",
                    JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);

            if (msgResult == JOptionPane.OK_OPTION) {
                String message = messageField.getText().trim();
                if (message.isEmpty()) {
                    JOptionPane.showMessageDialog(frame, "Le message ne peut pas être vide.");
                    return;
                }
                sendMulticastAsPrivateMessages(selectedRecipients, message);
            }
        }
    }

    // --- Envoi Broadcast en messages privés ---
    private void sendBroadcastAsPrivateMessages(String message) {
        List<String> recipients = new ArrayList<>();
        for (int i = 0; i < discussionModel.getSize(); i++) {
            String item = discussionModel.getElementAt(i);
            if (!item.startsWith("Groupe:") && !item.equals("Broadcast") && 
                !item.startsWith("Multicast:") && !item.equals(username)) {
                recipients.add(item);
            }
        }

        if (recipients.isEmpty()) {
            JOptionPane.showMessageDialog(frame, "Aucun destinataire disponible.");
            return;
        }

        // Envoyer le message en privé à chaque destinataire
        for (String recipient : recipients) {
            out.println("@" + recipient + ":" + message);
            addToHistory(recipient, "Moi: " + message);
        }

        JOptionPane.showMessageDialog(frame, 
                "Message broadcast envoyé à " + recipients.size() + " utilisateur(s).");
    }

    // --- Envoi Multicast en messages privés ---
    private void sendMulticastAsPrivateMessages(List<String> recipients, String message) {
        // Envoyer le message en privé à chaque destinataire sélectionné
        for (String recipient : recipients) {
            out.println("@" + recipient + ":" + message);
            addToHistory(recipient, "Moi: " + message);
        }

        JOptionPane.showMessageDialog(frame, 
                "Message multicast envoyé à " + recipients.size() + " utilisateur(s).");
    }

    // --- Recherche ---
    private void performSearch() {
        String input = topField.getText().trim();
        // Ignore placeholder
        if ("Rechercher...".equals(input)) input = "";
        if (input.isEmpty()) {
            // Si la recherche est vide, afficher tous les amis
            discussionList.clearSelection();
            for (int i = 0; i < discussionModel.getSize(); i++) {
                String item = discussionModel.getElementAt(i);
                // Afficher uniquement les utilisateurs (pas les groupes, broadcast, etc.)
                if (!item.startsWith("Groupe:") && !item.equals("Broadcast") && 
                    !item.startsWith("Multicast:")) {
                    discussionList.addSelectionInterval(i, i);
                }
            }
            return;
        }
        String[] tokens = Arrays.stream(input.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .toArray(String[]::new);
        discussionList.clearSelection();
        boolean found = false;
        for (int i = 0; i < discussionModel.getSize(); i++) {
            String item = discussionModel.getElementAt(i);
            // Ignorer les groupes, broadcast, multicast
            if (item.startsWith("Groupe:") || item.equals("Broadcast") || item.startsWith("Multicast:")) {
                continue;
            }
            String candidate = item.toLowerCase(Locale.ROOT);
            for (String token : tokens) {
                if (candidate.contains(token.toLowerCase(Locale.ROOT))) {
                    discussionList.addSelectionInterval(i, i);
                    found = true;
                    break;
                }
            }
        }
        if (!found) {
            JOptionPane.showMessageDialog(frame, "Aucun résultat pour « " + input + " ».");
        } else {
            topField.setText("");
            topField.requestFocus();
        }
    }

    private void openGroupMenu() {
        String[] options = {"Créer un groupe", "Gérer un groupe", "Annuler"};
        int choice = JOptionPane.showOptionDialog(frame,
                "Que souhaitez-vous faire ?",
                "Groupes",
                JOptionPane.YES_NO_CANCEL_OPTION,
                JOptionPane.PLAIN_MESSAGE,
                null,
                options,
                options[0]);
        if (choice == 0) {
            createGroup();
        } else if (choice == 1) {
            manageExistingGroup();
        }
    }

    // --- Création groupe ---
    private void createGroup() {
        List<String> contacts = getContactsForGroupActions();
        if (contacts.isEmpty()) {
            JOptionPane.showMessageDialog(frame, "Aucun contact disponible pour créer un groupe.");
            return;
        }

        List<JCheckBox> boxes = new ArrayList<>();
        for (String name : contacts) {
            JCheckBox box = new JCheckBox(name);
            styleCheckbox(box);
            if (name.equals(username)) {
                box.setSelected(true);
                box.setEnabled(false);
            }
            boxes.add(box);
        }

        JTextField groupNameField = new JTextField();
        styleTextField(groupNameField);

        JPanel panel = new JPanel();
        panel.setLayout(new BoxLayout(panel, BoxLayout.Y_AXIS));
        panel.setBackground(COLOR_PANEL);
        panel.setBorder(new EmptyBorder(14, 18, 14, 18));

        JLabel groupLabel = new JLabel("Nom du groupe :");
        groupLabel.setForeground(COLOR_TEXT_MUTED);
        panel.add(groupLabel);
        panel.add(Box.createVerticalStrut(6));
        panel.add(groupNameField);
        panel.add(Box.createVerticalStrut(12));
        JLabel infoLabel = new JLabel("Sélectionnez les membres :");
        infoLabel.setForeground(COLOR_TEXT_MUTED);
        panel.add(infoLabel);
        panel.add(Box.createVerticalStrut(6));

        JPanel checkboxPanel = new JPanel();
        checkboxPanel.setLayout(new BoxLayout(checkboxPanel, BoxLayout.Y_AXIS));
        checkboxPanel.setBackground(COLOR_PANEL);
        for (JCheckBox box : boxes) {
            box.setAlignmentX(Component.LEFT_ALIGNMENT);
            checkboxPanel.add(box);
        }
        JScrollPane scroll = new JScrollPane(checkboxPanel);
        scroll.setPreferredSize(new Dimension(320, 200));
        scroll.getViewport().setBackground(COLOR_PANEL);
        scroll.setBorder(new CompoundBorder(
                new RoundedBorder(18, COLOR_BORDER),
                new EmptyBorder(8, 8, 8, 8)
        ));
        panel.add(scroll);

        int result = JOptionPane.showConfirmDialog(frame, panel, "Créer un groupe", JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
        if (result == JOptionPane.OK_OPTION) {
            String groupName = groupNameField.getText().trim();
            List<String> members = new ArrayList<>();
            for (JCheckBox box : boxes) if (box.isSelected()) members.add(box.getText());
            if (!members.contains(username)) members.add(username);
            members.removeIf(String::isBlank);
            if (!groupName.isEmpty() && !members.isEmpty()) {
                out.println("GROUP:" + groupName + ":" + String.join(",", members));
                applyGroupMembershipLocally(groupName, new HashSet<>(members));
                String key = "Groupe:" + groupName;
                currentTarget = key;
                showHistory(key);
            } else {
                JOptionPane.showMessageDialog(frame, "Veuillez saisir un nom et sélectionner des membres.");
            }
        }
    }

    private void manageExistingGroup() {
        List<String> userGroups = new ArrayList<>();
        for (Map.Entry<String, Set<String>> entry : groupMembers.entrySet()) {
            if (entry.getValue().contains(username)) userGroups.add(entry.getKey());
        }
        if (userGroups.isEmpty()) {
            JOptionPane.showMessageDialog(frame, "Vous n'êtes membre d'aucun groupe à modifier.");
            return;
        }
        Collections.sort(userGroups);
        String selection = (String) JOptionPane.showInputDialog(frame,
                "Choisissez un groupe à modifier :",
                "Gérer un groupe",
                JOptionPane.PLAIN_MESSAGE,
                null,
                userGroups.toArray(),
                userGroups.get(0));
        if (selection == null || selection.isBlank()) return;
        editGroupMembers(selection);
    }

    private void editGroupMembers(String groupName) {
        Set<String> currentMembers = new HashSet<>(groupMembers.getOrDefault(groupName, new HashSet<>()));
        currentMembers.add(username);
        List<String> contacts = getContactsForGroupActions();
        if (contacts.isEmpty()) {
            JOptionPane.showMessageDialog(frame, "Aucun contact disponible.");
            return;
        }

        List<JCheckBox> checkBoxes = new ArrayList<>();
        for (String contact : contacts) {
            JCheckBox box = new JCheckBox(contact);
            styleCheckbox(box);
            boolean isMember = currentMembers.contains(contact);
            box.setSelected(isMember);
            if (contact.equals(username)) {
                box.setSelected(true);
                box.setEnabled(false);
            }
            checkBoxes.add(box);
        }

        JPanel panel = new JPanel();
        panel.setLayout(new BoxLayout(panel, BoxLayout.Y_AXIS));
        panel.setBackground(COLOR_PANEL);
        panel.setBorder(new EmptyBorder(14, 18, 14, 18));
        JLabel label = new JLabel("Membres du groupe « " + groupName + " » :");
        label.setForeground(COLOR_TEXT_MUTED);
        panel.add(label);
        panel.add(Box.createVerticalStrut(8));
        JPanel checkboxPanel = new JPanel();
        checkboxPanel.setLayout(new BoxLayout(checkboxPanel, BoxLayout.Y_AXIS));
        checkboxPanel.setBackground(COLOR_PANEL);
        for (JCheckBox box : checkBoxes) {
            box.setAlignmentX(Component.LEFT_ALIGNMENT);
            checkboxPanel.add(box);
        }
        JScrollPane scroll = new JScrollPane(checkboxPanel);
        scroll.setPreferredSize(new Dimension(320, 220));
        scroll.getViewport().setBackground(COLOR_PANEL);
        scroll.setBorder(new CompoundBorder(
                new RoundedBorder(18, COLOR_BORDER),
                new EmptyBorder(8, 8, 8, 8)
        ));
        panel.add(scroll);

        int result = JOptionPane.showConfirmDialog(frame, panel, "Modifier le groupe", JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
        if (result != JOptionPane.OK_OPTION) return;

        Set<String> desiredMembers = new HashSet<>();
        for (JCheckBox box : checkBoxes) {
            if (box.isSelected()) desiredMembers.add(box.getText());
        }
        desiredMembers.add(username);
        if (desiredMembers.isEmpty()) {
            JOptionPane.showMessageDialog(frame, "Un groupe doit contenir au moins un membre.");
            return;
        }

        List<String> toAdd = new ArrayList<>();
        for (String member : desiredMembers) if (!currentMembers.contains(member)) toAdd.add(member);
        List<String> toRemove = new ArrayList<>();
        for (String member : currentMembers) if (!desiredMembers.contains(member)) toRemove.add(member);

        if (toAdd.isEmpty() && toRemove.isEmpty()) {
            JOptionPane.showMessageDialog(frame, "Aucun changement à appliquer.");
            return;
        }

        if (!toAdd.isEmpty()) {
            out.println("GROUP_UPDATE:" + groupName + ":ADD:" + String.join(",", toAdd));
        }
        if (!toRemove.isEmpty()) {
            out.println("GROUP_UPDATE:" + groupName + ":REMOVE:" + String.join(",", toRemove));
        }

        Set<String> updatedMembers = new HashSet<>(currentMembers);
        updatedMembers.addAll(toAdd);
        updatedMembers.removeAll(toRemove);
        applyGroupMembershipLocally(groupName, updatedMembers);
    }

    private List<String> getContactsForGroupActions() {
        List<String> contacts = new ArrayList<>();
        for (int i = 0; i < discussionModel.getSize(); i++) {
            String entry = discussionModel.getElementAt(i);
            if (!entry.startsWith("Groupe:") && !entry.equals("Broadcast") && !entry.startsWith("Multicast:")) {
                contacts.add(entry);
            }
        }
        if (!contacts.contains(username)) contacts.add(username);
        return contacts;
    }

    private void styleCheckbox(AbstractButton box) {
        box.setBackground(COLOR_PANEL);
        box.setForeground(COLOR_TEXT_DARK);
        box.setFocusPainted(false);
        box.setOpaque(false);
    }


    private void showHelp() {
        JOptionPane.showMessageDialog(frame,
                "📘 Aide Room Chat\n\n" +
                        "• Cliquez sur un nom pour discuter en privé\n" +
                        "• Cliquez sur 'Créer un groupe' pour créer un salon multiclients\n" +
                        "• Utilisez la barre en haut pour multicast / broadcast :\n" +
                        "  - #nom1,nom2: message → crée discussion Multicast\n" +
                        "  - #ALL: message → crée discussion Broadcast\n" +
                        "• Surbrillance pour messages non lus\n",
                "Aide", JOptionPane.INFORMATION_MESSAGE);
    }

    private void updateDiscussions(String list) {
        SwingUtilities.invokeLater(() -> {
            for (String name : list.split(",")) {
                if (!name.equals(username) && !discussionModel.contains(name)) {
                    discussionModel.addElement(name);
                    history.put(name, new ArrayList<>());
                }
            }
        });
    }

    private void processGroupSync(String payload) {
        String groupName;
        Set<String> members = new HashSet<>();
        boolean membershipProvided = payload.contains(":");
        if (membershipProvided) {
            String[] parts = payload.split(":", 2);
            groupName = parts[0];
            if (parts.length > 1 && !parts[1].isBlank()) {
                for (String token : parts[1].split(",")) {
                    String trimmed = token.trim();
                    if (!trimmed.isEmpty()) members.add(trimmed);
                }
            }
        } else {
            groupName = payload.trim();
            if (groupName.isEmpty()) return;
            Set<String> knownMembers = groupMembers.get(groupName);
            if (knownMembers != null && !knownMembers.isEmpty()) {
                members.addAll(knownMembers);
            } else {
                members.add(username);
            }
        }
        if (!membershipProvided && members.isEmpty()) members.add(username);
        applyGroupMembershipLocally(groupName, members);
    }

    private void applyGroupMembershipLocally(String groupName, Set<String> members) {
        SwingUtilities.invokeLater(() -> {
            groupMembers.put(groupName, new HashSet<>(members));
            String key = "Groupe:" + groupName;
            boolean containsUser = members.contains(username);
            boolean alreadyPresent = discussionModel.contains(key);
            if (containsUser && !alreadyPresent) {
                discussionModel.addElement(key);
                history.putIfAbsent(key, new ArrayList<>());
            } else if (!containsUser && alreadyPresent) {
                removeDiscussion(key);
            }
            discussionList.repaint();
        });
    }

    private void removeDiscussion(String key) {
        int index = discussionModel.indexOf(key);
        if (index >= 0) {
            discussionModel.remove(index);
        }
        history.remove(key);
        if (key.equals(currentTarget)) {
            currentTarget = "";
            chatArea.setText("");
        }
    }

    private void addToHistory(String target, String msg) {
        history.computeIfAbsent(target, k -> new ArrayList<>()).add(msg);
    }

    private void showHistory(String target) {
        chatArea.setText("");
        for (String m : history.getOrDefault(target, new ArrayList<>()))
            chatArea.append(formatMessage(m) + "\n");
        unreadTargets.remove(target);
        discussionList.repaint();
    }

    private void highlightDiscussion(String target) {
        if (target == null || target.isBlank()) return;
        unreadTargets.add(target);
        discussionList.repaint();
    }

    private String formatMessage(String msg) {
        if (msg.startsWith("Moi")) return "→ " + msg;
        return "← " + msg;
    }

    private String detectSource(String msg) {
        if (msg.startsWith("[")) {
            int end = msg.indexOf("]");
            if (end > 1) return "Groupe:" + msg.substring(1, end);
        } else if (msg.startsWith("[Broadcast]")) return "Broadcast";
        else if (msg.startsWith("[Multicast]")) {
            if (currentTarget != null && currentTarget.startsWith("Multicast:")) return currentTarget;
            return "Multicast";
        }
        else if (msg.contains(":")) return msg.split(":")[0];
        return "Inconnu";
    }

    private static class RoundedBorder implements Border {
        private final int radius;
        private final Color lineColor;

        RoundedBorder(int radius, Color lineColor) {
            this.radius = radius;
            this.lineColor = lineColor;
        }

        @Override
        public Insets getBorderInsets(Component c) {
            return new Insets(6, 10, 6, 10);
        }

        @Override
        public boolean isBorderOpaque() {
            return false;
        }

        @Override
        public void paintBorder(Component c, Graphics g, int x, int y, int width, int height) {
            if (lineColor == null) return;
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setColor(lineColor);
            g2.drawRoundRect(x, y, width - 1, height - 1, radius, radius);
            g2.dispose();
        }
    }

    private static class GradientPanel extends JPanel {
        GradientPanel() {
            setOpaque(false);
        }

        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            GradientPaint paint = new GradientPaint(
                    0, 0, COLOR_GRADIENT_START,
                    getWidth(), getHeight(), COLOR_GRADIENT_END
            );
            g2.setPaint(paint);
            g2.fillRoundRect(0, 0, getWidth(), getHeight(), 32, 32);
            g2.dispose();
        }

        @Override
        public boolean isOpaque() {
            return false;
        }
    }

    private class ConversationCellRenderer extends DefaultListCellRenderer {
        @Override
        public Component getListCellRendererComponent(JList<?> list, Object value, int index,
                                                      boolean isSelected, boolean cellHasFocus) {
            JLabel label = (JLabel) super.getListCellRendererComponent(list, value, index, isSelected, cellHasFocus);
            label.setOpaque(true);
            label.setBorder(new EmptyBorder(8, 14, 8, 14));
            String text = value != null ? value.toString() : "";
            boolean isUnread = unreadTargets.contains(text);

            if (isSelected) {
                label.setBackground(COLOR_PANEL_ALT);
                label.setForeground(COLOR_TEXT_DARK);
                label.setFont(label.getFont().deriveFont(Font.BOLD));
            } else if (isUnread) {
                label.setBackground(lightenColor(COLOR_PANEL_ALT, 0.06f));
                label.setForeground(COLOR_ACCENT);
                label.setFont(label.getFont().deriveFont(Font.BOLD));
            } else {
                label.setBackground(COLOR_PANEL);
                label.setForeground(COLOR_TEXT_DARK);
                label.setFont(label.getFont().deriveFont(Font.PLAIN));
            }
            return label;
        }
    }
    
    // Update renderer to dark theme
    private class DarkConversationCellRenderer extends DefaultListCellRenderer {
        @Override
        public Component getListCellRendererComponent(JList<?> list, Object value, int index, boolean isSelected, boolean cellHasFocus) {
            JLabel label = (JLabel) super.getListCellRendererComponent(list, value, index, isSelected, cellHasFocus);
            label.setOpaque(true);
            label.setBorder(new EmptyBorder(8, 14, 8, 14));
            String text = value != null ? value.toString() : "";
            boolean isUnread = unreadTargets.contains(text);

            // Compose a small HTML snippet for nicer typography
            String displayText;
            if (text.startsWith("Groupe:")) {
                String name = text.substring(7);
                displayText = "<html><div style='font-weight:bold;'>" + name + "</div><div style='color:#B9BBBE;font-size:11px;'>Groupe</div></html>";
            } else if ("Broadcast".equals(text)) {
                displayText = "<html><div style='font-weight:bold;'>Broadcast</div></html>";
            } else {
                displayText = "<html><div style='font-weight:bold;'>" + text + "</div></html>";
            }
            label.setText(displayText);
            label.setIcon(isUnread ? new DotIcon(COLOR_ACCENT, 10) : null);
            label.setIconTextGap(10);

            if (isSelected) {
                label.setBackground(COLOR_ACCENT.darker());
                label.setForeground(Color.WHITE);
            } else if (isUnread) {
                label.setBackground(new Color(0x2E3940));
                label.setForeground(COLOR_ACCENT);
            } else {
                label.setBackground(COLOR_PANEL);
                label.setForeground(COLOR_TEXT_DARK);
            }
            label.setFont(UI_FONT);
            return label;
        }
    }

    // Simple circular dot icon used to mark unread items
    private class DotIcon implements Icon {
        private final Color color;
        private final int size;

        DotIcon(Color color, int size) {
            this.color = color;
            this.size = size;
        }

        @Override
        public int getIconWidth() {
            return size;
        }

        @Override
        public int getIconHeight() {
            return size;
        }

        @Override
        public void paintIcon(Component c, Graphics g, int x, int y) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setColor(color);
            g2.fillOval(x, y, size, size);
            g2.dispose();
        }
    }

    public static void main(String[] args) throws Exception {
        new ChatClient("127.0.0.1");
    }
}
