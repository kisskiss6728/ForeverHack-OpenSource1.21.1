package dev.kissoo.mod.gui;

import dev.kissoo.core.impl.UserConfig;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;
import java.awt.event.*;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.util.concurrent.CountDownLatch;

public class UserLoginFrame extends JFrame {
    private static String confirmedUsername = null;
    private static CountDownLatch latch;
    private static UserLoginFrame instance;

    private JTextField usernameField;
    private JButton loginButton;
    private JButton closeButton;
    private JLabel startingLabel;
    private UserConfig config;
    private Timer autoConfirmTimer;
    private volatile boolean isConfirming = false;
    private Point dragStart;
    private float animTime = 0f;
    private Timer bgAnimationTimer;
    private BufferedImage blurredBackground;
    private int screenOffsetX;
    private int screenOffsetY;
    private double backgroundScaleX = 1.0;
    private double backgroundScaleY = 1.0;
    private double uiScale = 1.0;

    public UserLoginFrame(CountDownLatch latch) {
        UserLoginFrame.latch = latch;
        config = UserConfig.load();
        instance = this;
        captureAndBlurScreen();

        initUI();
    }
    private void captureAndBlurScreen() {
        try {
            Robot robot = new Robot();
            Rectangle screenBounds = new Rectangle();
            for (GraphicsDevice gd : GraphicsEnvironment.getLocalGraphicsEnvironment().getScreenDevices()) {
                screenBounds = screenBounds.union(gd.getDefaultConfiguration().getBounds());
            }
            screenOffsetX = screenBounds.x;
            screenOffsetY = screenBounds.y;
            BufferedImage capture = robot.createScreenCapture(screenBounds);
            backgroundScaleX = capture.getWidth() / Math.max(1.0, screenBounds.getWidth());
            backgroundScaleY = capture.getHeight() / Math.max(1.0, screenBounds.getHeight());
            int scale = 15;
            int w = capture.getWidth() / scale;
            int h = capture.getHeight() / scale;

            BufferedImage downscaled = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
            Graphics2D g = downscaled.createGraphics();
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g.drawImage(capture, 0, 0, w, h, null);
            g.dispose();

            blurredBackground = new BufferedImage(capture.getWidth(), capture.getHeight(), BufferedImage.TYPE_INT_RGB);
            Graphics2D g2 = blurredBackground.createGraphics();
            g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            g2.drawImage(downscaled, 0, 0, capture.getWidth(), capture.getHeight(), null);
            g2.setColor(new Color(15, 15, 20, 160));
            g2.fillRect(0, 0, capture.getWidth(), capture.getHeight());
            g2.dispose();
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private void initUI() {
        setTitle("ForeverClient");
        setDefaultCloseOperation(JFrame.DO_NOTHING_ON_CLOSE);
        setResizable(false);
        setAlwaysOnTop(true);
        setUndecorated(true);
        setBackground(new Color(0, 0, 0, 0));
        uiScale = calculateUiScale();

        JPanel mainPanel = new JPanel() {
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2d = (Graphics2D) g.create();
                g2d.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

                Shape roundShape = new RoundRectangle2D.Double(0, 0, getWidth(), getHeight(), s(18), s(18));
                g2d.clip(roundShape);
                if (blurredBackground != null) {
                    Point loc = UserLoginFrame.this.getLocation();
                    int sx = (int) Math.round((loc.x - screenOffsetX) * backgroundScaleX);
                    int sy = (int) Math.round((loc.y - screenOffsetY) * backgroundScaleY);
                    int sw = (int) Math.round(getWidth() * backgroundScaleX);
                    int sh = (int) Math.round(getHeight() * backgroundScaleY);
                    sx = Math.max(0, Math.min(sx, blurredBackground.getWidth() - 1));
                    sy = Math.max(0, Math.min(sy, blurredBackground.getHeight() - 1));
                    sw = Math.max(1, Math.min(sw, blurredBackground.getWidth() - sx));
                    sh = Math.max(1, Math.min(sh, blurredBackground.getHeight() - sy));
                    g2d.drawImage(blurredBackground, 0, 0, getWidth(), getHeight(),
                            sx, sy, sx + sw, sy + sh, null);
                } else {
                    GradientPaint base = new GradientPaint(
                            0, 0, new Color(25, 25, 34),
                            0, getHeight(), new Color(12, 12, 18)
                    );
                    g2d.setPaint(base);
                    g2d.fill(roundShape);
                }

                int cx1 = (int) (getWidth() / 2 + Math.sin(animTime * 0.8) * s(110));
                int cy1 = (int) (getHeight() / 2 + Math.cos(animTime * 0.5) * s(60));
                int r1 = s(160);
                RadialGradientPaint p1 = new RadialGradientPaint(cx1, cy1, r1,
                        new float[]{0f, 1f},
                        new Color[]{new Color(140, 60, 255, 110), new Color(140, 60, 255, 0)}
                );
                g2d.setPaint(p1);
                g2d.fillOval(cx1 - r1, cy1 - r1, r1 * 2, r1 * 2);

                int cx2 = (int) (getWidth() / 2 + Math.cos(animTime * 0.6) * s(130));
                int cy2 = (int) (getHeight() / 2 + Math.sin(animTime * 0.7) * s(70));
                int r2 = s(190);
                RadialGradientPaint p2 = new RadialGradientPaint(cx2, cy2, r2,
                        new float[]{0f, 1f},
                        new Color[]{new Color(40, 120, 255, 90), new Color(40, 120, 255, 0)}
                );
                g2d.setPaint(p2);
                g2d.fillOval(cx2 - r2, cy2 - r2, r2 * 2, r2 * 2);

                GradientPaint glassGloss = new GradientPaint(
                        0, 0, new Color(255, 255, 255, 12),
                        0, getHeight() / 2f, new Color(255, 255, 255, 0)
                );
                g2d.setPaint(glassGloss);
                g2d.fillRect(0, 0, getWidth(), getHeight() / 2);

                g2d.dispose();
                Graphics2D gBorder = (Graphics2D) g.create();
                gBorder.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                gBorder.setColor(new Color(255, 255, 255, 40));
                gBorder.setStroke(new BasicStroke(1.0f));
                gBorder.draw(new RoundRectangle2D.Double(0.5, 0.5, getWidth() - 1, getHeight() - 1, s(18), s(18)));
                gBorder.dispose();
            }
        };

        mainPanel.setLayout(null);
        mainPanel.setOpaque(false);
        mainPanel.setPreferredSize(new Dimension(s(360), s(200)));
        setContentPane(mainPanel);
        bgAnimationTimer = new Timer(16, e -> {
            animTime += 0.05f;
            mainPanel.repaint();
        });
        bgAnimationTimer.start();

        mainPanel.addMouseListener(new MouseAdapter() {
            @Override
            public void mousePressed(MouseEvent e) { dragStart = e.getPoint(); }
        });
        mainPanel.addMouseMotionListener(new MouseMotionAdapter() {
            @Override
            public void mouseDragged(MouseEvent e) {
                Point cur = e.getLocationOnScreen();
                setLocation(cur.x - dragStart.x, cur.y - dragStart.y);
            }
        });

        closeButton = new JButton() {
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2d = (Graphics2D) g.create();
                g2d.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                if (getModel().isRollover()) {
                    g2d.setColor(new Color(220, 60, 60, 200));
                    g2d.fillOval(2, 2, getWidth() - 4, getHeight() - 4);
                }
                g2d.setColor(new Color(220, 220, 220));
                g2d.setStroke(new BasicStroke(1.8f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                int pad = s(6);
                g2d.drawLine(pad, pad, getWidth() - pad, getHeight() - pad);
                g2d.drawLine(getWidth() - pad, pad, pad, getHeight() - pad);
                g2d.dispose();
            }
            @Override
            public void repaint(long tm, int x, int y, int width, int height) {
                Container p = getParent();
                if (p != null) p.repaint(tm, getX() + x, getY() + y, width, height);
                else super.repaint(tm, x, y, width, height);
            }
        };
        closeButton.setBounds(s(330), s(8), s(22), s(22));
        closeButton.setOpaque(false);
        closeButton.setContentAreaFilled(false);
        closeButton.setBorderPainted(false);
        closeButton.setFocusPainted(false);
        closeButton.setCursor(new Cursor(Cursor.HAND_CURSOR));
        closeButton.addActionListener(e -> {
            if(!isConfirming) {
                int result = JOptionPane.showConfirmDialog(UserLoginFrame.this, "Exit ForeverClient?", "Confirm Exit", JOptionPane.YES_NO_OPTION);
                if (result == JOptionPane.YES_OPTION) System.exit(0);
            }
        });
        mainPanel.add(closeButton);

        JLabel titleLabel = new JLabel("ForeverClient", SwingConstants.CENTER);
        titleLabel.setFont(font(Font.BOLD, 15));
        titleLabel.setForeground(new Color(230, 230, 255));
        titleLabel.setBounds(0, s(10), s(360), s(24));
        mainPanel.add(titleLabel);

        JPanel separator = new JPanel() {
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2d = (Graphics2D) g.create();
                GradientPaint gp = new GradientPaint(0, 0, new Color(255, 255, 255, 0), getWidth() / 2f, 0, new Color(255, 255, 255, 80), true);
                g2d.setPaint(gp);
                g2d.fillRect(0, 0, getWidth(), getHeight());
                g2d.dispose();
            }
        };
        separator.setOpaque(false);
        separator.setBounds(s(30), s(40), s(300), Math.max(1, s(1)));
        mainPanel.add(separator);

        JLabel userLabel = new JLabel("UserName", SwingConstants.CENTER);
        userLabel.setFont(font(Font.PLAIN, 12));
        userLabel.setForeground(new Color(210, 210, 220));
        userLabel.setBounds(s(130), s(55), s(100), s(18));
        mainPanel.add(userLabel);

        usernameField = new JTextField() {
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2d = (Graphics2D) g.create();
                g2d.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2d.setColor(new Color(0, 0, 0, 120));
                g2d.fill(new RoundRectangle2D.Double(0, 0, getWidth(), getHeight(), s(10), s(10)));

                if (isFocusOwner()) g2d.setColor(new Color(160, 120, 255, 220));
                else g2d.setColor(new Color(255, 255, 255, 70));

                g2d.setStroke(new BasicStroke(Math.max(1.0f, s(1.2f))));
                g2d.draw(new RoundRectangle2D.Double(0.5, 0.5, getWidth() - 1, getHeight() - 1, s(10), s(10)));
                g2d.dispose();
                super.paintComponent(g);
            }
            @Override
            public void repaint(long tm, int x, int y, int width, int height) {
                Container p = getParent();
                if (p != null) p.repaint(tm, getX() + x, getY() + y, width, height);
                else super.repaint(tm, x, y, width, height);
            }
        };
        usernameField.setBounds(s(50), s(78), s(260), s(28));
        usernameField.setFont(font(Font.PLAIN, 13));
        usernameField.setForeground(Color.WHITE);
        usernameField.setCaretColor(new Color(200, 180, 255));
        usernameField.setOpaque(false);
        usernameField.setBorder(new EmptyBorder(s(2), s(10), s(2), s(10)));
        mainPanel.add(usernameField);

        usernameField.addFocusListener(new FocusAdapter() {
            @Override public void focusGained(FocusEvent e) { usernameField.repaint(); }
            @Override public void focusLost(FocusEvent e) { usernameField.repaint(); }
        });

        loginButton = new JButton("Into") {
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2d = (Graphics2D) g.create();
                g2d.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                if (getModel().isRollover()) g2d.setColor(new Color(140, 100, 255, 180));
                else g2d.setColor(new Color(100, 70, 200, 150));

                g2d.fill(new RoundRectangle2D.Double(0, 0, getWidth(), getHeight(), s(10), s(10)));
                g2d.setColor(new Color(255, 255, 255, 60));
                g2d.setStroke(new BasicStroke(1.0f));
                g2d.draw(new RoundRectangle2D.Double(0.5, 0.5, getWidth() - 1, getHeight() - 1, s(10), s(10)));

                g2d.setColor(Color.WHITE);
                g2d.setFont(getFont());
                FontMetrics fm = g2d.getFontMetrics();
                int x = (getWidth() - fm.stringWidth(getText())) / 2;
                int y = (getHeight() + fm.getAscent() - fm.getDescent()) / 2;
                g2d.drawString(getText(), x, y);
                g2d.dispose();
            }
            @Override
            public void repaint(long tm, int x, int y, int width, int height) {
                Container p = getParent();
                if (p != null) p.repaint(tm, getX() + x, getY() + y, width, height);
                else super.repaint(tm, x, y, width, height);
            }
        };
        loginButton.setBounds(s(130), s(130), s(100), s(32));
        loginButton.setFont(font(Font.BOLD, 13));
        loginButton.setOpaque(false);
        loginButton.setContentAreaFilled(false);
        loginButton.setBorderPainted(false);
        loginButton.setFocusPainted(false);
        loginButton.setCursor(new Cursor(Cursor.HAND_CURSOR));
        loginButton.addActionListener(e -> confirmLogin());
        mainPanel.add(loginButton);

        startingLabel = new JLabel("Starting Game...", SwingConstants.CENTER);
        startingLabel.setFont(font(Font.BOLD, 14));
        startingLabel.setForeground(new Color(220, 200, 255));
        startingLabel.setBounds(s(100), s(130), s(160), s(32));
        startingLabel.setVisible(false);
        mainPanel.add(startingLabel);

        pack();
        centerOnPrimaryScreen();
        setShape(new RoundRectangle2D.Double(0, 0, getWidth(), getHeight(), s(18), s(18)));

        String lastUser = config.getLastUsername();
        if (lastUser != null && !lastUser.isEmpty()) {
            usernameField.setText(lastUser);
        }

        usernameField.addActionListener(e -> confirmLogin());
        usernameField.addKeyListener(new KeyAdapter() {
            @Override public void keyReleased(KeyEvent e) { checkAutoConfirm(); }
        });

        addWindowListener(new WindowAdapter() {
            @Override
            public void windowOpened(WindowEvent e) {
                SwingUtilities.invokeLater(() -> {
                    usernameField.requestFocusInWindow();
                    usernameField.selectAll();
                    checkAutoConfirm();
                });
            }
        });
    }

    private void checkAutoConfirm() {
        String input = usernameField.getText().trim();
        String saved = config.getLastUsername();

        if (autoConfirmTimer != null && autoConfirmTimer.isRunning()) autoConfirmTimer.stop();

        if (!input.isEmpty() && input.equals(saved)) {
            final int[] countdown = {3};
            autoConfirmTimer = new Timer(1000, e -> {
                if (countdown[0] > 0) {
                    loginButton.setText("Into (" + countdown[0] + "s)");
                    loginButton.repaint();
                    countdown[0]--;
                } else {
                    autoConfirmTimer.stop();
                    confirmLogin();
                }
            });
            loginButton.setText("Into (3s)");
            loginButton.repaint();
            autoConfirmTimer.setInitialDelay(0);
            autoConfirmTimer.start();
        } else {
            loginButton.setText("Into");
            loginButton.repaint();
        }
    }

    private double calculateUiScale() {
        return 1.0;
    }

    private int s(int value) {
        return Math.max(1, (int) Math.round(value * uiScale));
    }

    private float s(float value) {
        return (float) Math.max(1.0, value * uiScale);
    }

    private Font font(int style, int size) {
        return new Font("Segoe UI", style, s(size));
    }

    private void centerOnPrimaryScreen() {
        GraphicsConfiguration configuration = GraphicsEnvironment
                .getLocalGraphicsEnvironment()
                .getDefaultScreenDevice()
                .getDefaultConfiguration();
        Rectangle bounds = configuration.getBounds();
        Insets insets = Toolkit.getDefaultToolkit().getScreenInsets(configuration);
        int usableX = bounds.x + insets.left;
        int usableY = bounds.y + insets.top;
        int usableW = bounds.width - insets.left - insets.right;
        int usableH = bounds.height - insets.top - insets.bottom;
        setLocation(usableX + (usableW - getWidth()) / 2, usableY + (usableH - getHeight()) / 2);
    }

    private void confirmLogin() {
        if (isConfirming) return;
        isConfirming = true;

        if (autoConfirmTimer != null && autoConfirmTimer.isRunning()) autoConfirmTimer.stop();

        String username = usernameField.getText().trim();

        if (username.isEmpty() || username.length() < 3 || username.length() > 16) {
            JOptionPane.showMessageDialog(this, "Username must be 3-16 characters!", "Error", JOptionPane.ERROR_MESSAGE);
            isConfirming = false;
            return;
        }

        usernameField.setEnabled(false);
        loginButton.setVisible(false);
        startingLabel.setVisible(true);

        getContentPane().repaint();

        config.setLastUsername(username);
        config.save();
        confirmedUsername = username;

        if (latch != null) latch.countDown();
    }

    public static String showAndWait() {
        confirmedUsername = null;
        CountDownLatch localLatch = new CountDownLatch(1);

        SwingUtilities.invokeLater(() -> {
            new UserLoginFrame(localLatch).setVisible(true);
        });

        try {
            localLatch.await();
        } catch (InterruptedException e) {
            e.printStackTrace();
            Thread.currentThread().interrupt();
        }

        return confirmedUsername;
    }

    public static void destroyWindow() {
        if (instance != null) {
            SwingUtilities.invokeLater(() -> {
                if (instance.bgAnimationTimer != null) instance.bgAnimationTimer.stop();
                instance.dispose();
                instance = null;
            });
        }
    }
}
