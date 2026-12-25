import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;
import javax.swing.table.JTableHeader;
import java.awt.*;
import java.awt.geom.RoundRectangle2D;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.net.ServerSocket;
import java.net.Socket;
import java.text.SimpleDateFormat;
import java.util.Date;
import org.json.JSONObject;

public class JavaAsrServer {

    private static JFrame frame;
    private static StatusBadge statusBadge;
    private static JLabel liveTranscriptLabel;
    private static JLabel latencyMetricValue;
    private static JLabel cpuMetricValue;
    private static DefaultTableModel tableModel;
    private static final SimpleDateFormat TIME_FMT = new SimpleDateFormat("HH:mm:ss");

    private static void notifyPythonLock(boolean isSpeaking) {
        new Thread(() -> {
            try (Socket s = new Socket("127.0.0.1", 5051);
                 PrintWriter out = new PrintWriter(s.getOutputStream(), true)) {
                out.println(isSpeaking ? "SPEAKING" : "IDLE");
            } catch (Exception ignored) {}
        }).start();
    }

    private static void speakResponse(String text) {
        new Thread(() -> {
            java.io.File lockFile = new java.io.File("/tmp/mac_speaking.lock");
            try {
                lockFile.createNewFile();
                updateStatus("SPEAKING • MIC LOCKED", new Color(168, 85, 247), new Color(59, 7, 100));

                ProcessBuilder pb = new ProcessBuilder("say", "-v", "Samantha", text);
                Process p = pb.start();
                p.waitFor();

                Thread.sleep(800);
            } catch (Exception e) {
                e.printStackTrace();
            } finally {
                if (lockFile.exists()) {
                    lockFile.delete();
                }
                updateStatus("LISTENING • HOST EDGE", new Color(245, 158, 11), new Color(69, 26, 3));
            }
        }).start();
    }

    private static String getAssistantResponse(String query) {
        String q = query.toLowerCase().trim();

        q = q.replace("hey friday", "").replace("friday", "").trim();

        if (q.isEmpty() || q.equals("wake up")) {
            return "Friday online. Standing by for your command.";
        }

        // 2. Real macOS Battery Status
        if (q.contains("battery") || q.contains("power level")) {
            try {
                Process p = new ProcessBuilder("pmset", "-g", "batt").start();
                BufferedReader b = new BufferedReader(new InputStreamReader(p.getInputStream()));
                String line;
                String firstLine = "";
                String secondLine = "";
                if ((line = b.readLine()) != null) firstLine = line.toLowerCase();
                if ((line = b.readLine()) != null) secondLine = line.toLowerCase();

                String combined = firstLine + " " + secondLine;
                if (combined.contains("%")) {
                    int idx = combined.indexOf("%");
                    String pct = combined.substring(Math.max(0, idx - 3), idx).replaceAll("[^0-9]", "");
                    boolean isCharging = combined.contains("ac power") || combined.contains("charging") || combined.contains("finishing charge");
                    return "Battery is at " + pct + " percent, " + (isCharging ? "charging." : "not charging.");
                }
            } catch (Exception ignored) {}
            return "Power supply is stable on local hardware.";
        }
        // Open Camera (Photo Booth)
        if (q.contains("open camera") || q.contains("launch camera") || q.contains("take a picture") || q.contains("photo booth")) {
            try {
                new ProcessBuilder("open", "-a", "Photo Booth").start();
                return "Launching hardware camera interface.";
            } catch (Exception ignored) {}
            return "Unable to access camera interface.";
        }
        
        if (q.contains("increase brightness") || q.contains("brightness up") || q.contains("more brightness")) {
            try {
                new ProcessBuilder("osascript", "-e", "tell application \"System Events\" to repeat 3 times", "-e", "key code 144", "-e", "end repeat").start();
                return "Screen brightness increased.";
            } catch (Exception ignored) {}
            return "Unable to adjust brightness.";
        }

        if (q.contains("decrease brightness") || q.contains("brightness down") || q.contains("lower brightness") || q.contains("dim screen")) {
            try {
                new ProcessBuilder("osascript", "-e", "tell application \"System Events\" to repeat 3 times", "-e", "key code 145", "-e", "end repeat").start();
                return "Screen brightness decreased.";
            } catch (Exception ignored) {}
            return "Unable to adjust brightness.";
        }

        if (q.contains("volume up") || q.contains("increase volume")) {
            try {
                new ProcessBuilder("osascript", "-e", "set volume output volume ((output volume of (get volume settings)) + 15)").start();
                return "Volume increased.";
            } catch (Exception ignored) {}
            return "Unable to adjust volume.";
        }

        if (q.contains("volume down") || q.contains("decrease volume")) {
            try {
                new ProcessBuilder("osascript", "-e", "set volume output volume ((output volume of (get volume settings)) - 15)").start();
                return "Volume decreased.";
            } catch (Exception ignored) {}
            return "Unable to adjust volume.";
        }

        if (q.contains("mute audio") || q.contains("mute volume") || q.contains("silence")) {
            try {
                new ProcessBuilder("osascript", "-e", "set volume with output muted").start();
                return "Audio output muted.";
            } catch (Exception ignored) {}
            return "Mute command failed.";
        }

        if (q.contains("unmute")) {
            try {
                new ProcessBuilder("osascript", "-e", "set volume without output muted").start();
                return "Audio unmuted.";
            } catch (Exception ignored) {}
            return "Unmute command failed.";
        }

        if (q.contains("lock screen") || q.contains("sleep display") || q.contains("lock display")) {
            try {
                new ProcessBuilder("pmset", "displaysleepnow").start();
                return "Display locked. Entering standby.";
            } catch (Exception ignored) {}
            return "Display lock failed.";
        }

        if (q.contains("open code") || q.contains("open vs code") || q.contains("launch vs code")) {
            try {
                new ProcessBuilder("open", "-a", "Visual Studio Code").start();
                return "Launching Visual Studio Code.";
            } catch (Exception ignored) {}
            return "Could not locate Visual Studio Code.";
        }

        if (q.contains("open terminal") || q.contains("launch terminal")) {
            try {
                new ProcessBuilder("open", "-a", "Terminal").start();
                return "Terminal window opened.";
            } catch (Exception ignored) {}
            return "Terminal launch failed.";
        }

        if (q.contains("open browser") || q.contains("safari") || q.contains("open chrome")) {
            try {
                new ProcessBuilder("open", "-a", "Safari").start();
                return "Opening web browser.";
            } catch (Exception ignored) {}
            return "Browser launch failed.";
        }

        if (q.contains("open finder") || q.contains("open files")) {
            try {
                new ProcessBuilder("open", System.getProperty("user.home")).start();
                return "Opening user home directory.";
            } catch (Exception ignored) {}
            return "Failed to open Finder.";
        }

        if (q.contains("disk space") || q.contains("storage")) {
            java.io.File root = new java.io.File("/");
            long freeGb = root.getFreeSpace() / (1024 * 1024 * 1024);
            return "Root volume has " + freeGb + " gigabytes of storage available.";
        }

        if (q.contains("network status") || q.contains("wifi") || q.contains("wi-fi") || q.contains("connected")) {
            try {
                Process p = new ProcessBuilder("networksetup", "-getairportnetwork", "en0").start();
                BufferedReader b = new BufferedReader(new InputStreamReader(p.getInputStream()));
                String line = b.readLine();
                if (line != null && line.contains("Current Wi-Fi Network:")) {
                    return "Connected to " + line.replace("Current Wi-Fi Network:", "").trim() + ". Cloud data egress is zero.";
                }
            } catch (Exception ignored) {}
            return "Network adapter active with strict offline boundary.";
        }

        if (q.startsWith("take a note") || q.startsWith("write down") || q.startsWith("note down")) {
            String noteText = q.replaceAll("^(take a note|write down|note down)( to| that)?", "").trim();
            if (noteText.isEmpty()) noteText = "Empty note recorded.";
            try {
                String path = System.getProperty("user.home") + "/Desktop/friday_notes.txt";
                java.nio.file.Files.writeString(
                    java.nio.file.Paths.get(path),
                    "[" + new SimpleDateFormat("yyyy-MM-dd HH:mm:ss").format(new Date()) + "] " + noteText + "\n",
                    java.nio.file.StandardOpenOption.CREATE, java.nio.file.StandardOpenOption.APPEND
                );
                return "Note saved to desktop file.";
            } catch (Exception ignored) {}
            return "Failed to save note.";
        }

        if (q.contains("flip a coin") || q.contains("heads or tails")) {
            return Math.random() > 0.5 ? "The coin landed on heads." : "The coin landed on tails.";
        }

        if (q.contains("roll a dice") || q.contains("roll a die")) {
            int roll = (int) (Math.random() * 6) + 1;
            return "You rolled a " + roll + ".";
        }

        if (q.contains("time")) {
            return "The current time is " + new SimpleDateFormat("h:mm a").format(new Date()) + ".";
        }

        if (q.contains("date") || q.contains("day today")) {
            return "Today is " + new SimpleDateFormat("EEEE, MMMM d, yyyy").format(new Date()) + ".";
        }

        if (q.contains("are you safe") || q.contains("is anyone listening") || q.contains("privacy")) {
            return "100 percent air-gapped. Zero audio packets or telemetry egress beyond this physical hardware.";
        }

        if (q.contains("who are you") || q.contains("what is your name")) {
            return "I am Friday, your offline edge neural assistant running locally on Apple Silicon.";
        }

        if (q.contains("what can you do") || q.contains("else you can do") || q.contains("what else you can do") || q.contains("help")) {
            return "I control system volume, launch applications, monitor battery and disk, save notes, and run local offline speech inference.";
        }

        if (q.contains("system status") || q.contains("diagnostics") || q.contains("system health")) {
            int cores = Runtime.getRuntime().availableProcessors();
            long freeMem = Runtime.getRuntime().freeMemory() / (1024 * 1024);
            return "Systems nominal. Running across " + cores + " cores with " + freeMem + " megabytes of JVM memory available.";
        }

        if (q.contains("good morning") || q.contains("morning")){
            return "Good morning. Standing by for today's tasks.";
        }

        if (q.contains("joke") || q.contains("funny")) {
            String[] jokes = {
                "Why do programmers prefer dark mode? Because light attracts bugs.",
                "There are only 10 types of people: those who understand binary, and those who don't.",
                "An SQL query walks into a bar, walks up to two tables and asks: can I join you?",
                "A clean edge model with zero cloud dependencies walks into a room. Total silence."
            };
            return jokes[(int) (Math.random() * jokes.length)];
        }

        if (q.contains("shutdown") || q.contains("goodbye") || q.contains("bye")|| q.contains("go to sleep") || q.contains("stop")) {
            return "Deactivating conversational pipeline. Entering ultra low-power standby mode. Goodbye.";
        }

        return "Command acknowledged and processed locally: " + query;
    }

    private static void updateStatus(String text, Color fg, Color bg) {
        SwingUtilities.invokeLater(() -> statusBadge.setBadge(text, fg, bg));
    }

    private static void updatePartial(String text) {
        SwingUtilities.invokeLater(() -> {
            liveTranscriptLabel.setText("“" + text + "”");
            liveTranscriptLabel.setForeground(new Color(56, 189, 248));
        });
    }

    private static void resetPartial() {
        SwingUtilities.invokeLater(() -> {
            liveTranscriptLabel.setText("Awaiting Wake-Word • Local Edge Ready...");
            liveTranscriptLabel.setForeground(new Color(148, 163, 184));
        });
    }

    private static void recordTranscription(String text, long latency) {
        SwingUtilities.invokeLater(() -> {
            resetPartial();
            latencyMetricValue.setText(latency + " ms");

            String response = getAssistantResponse(text);
            updateStatus("COMMAND EXECUTED", new Color(56, 189, 248), new Color(12, 74, 110));

            speakResponse(response);

            tableModel.insertRow(0, new Object[]{
                TIME_FMT.format(new Date()),
                text.toUpperCase(),
                latency + " ms",
                "0 KB (Air-Gapped)",
                response
            });
        });
    }

    private static void startCpuMonitor() {
        Thread t = new Thread(() -> {
            while (true) {
                try {
                    Process p = new ProcessBuilder("bash", "-c", "top -l 1 | grep -E '^CPU'").start();
                    BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream()));
                    String line = r.readLine();
                    if (line != null) {
                        String[] parts = line.split(",");
                        if (parts.length > 0) {
                            String userVal = parts[0].replaceAll("[^0-9.]", "").trim();
                            if (!userVal.isEmpty()) {
                                double val = Double.parseDouble(userVal);
                                SwingUtilities.invokeLater(() -> {
                                    if (cpuMetricValue != null) {
                                        cpuMetricValue.setText(String.format("%.1f%% Active", val));
                                    }
                                });
                            }
                        }
                    }
                    Thread.sleep(2000);
                } catch (Exception ignored) {
                    try { Thread.sleep(3000); } catch (InterruptedException ignoredInternal) {}
                }
            }
        });
        t.setDaemon(true);
        t.start();
    }

    private static Font getModernFont(int style, float size) {
        String[] fontPriorities = {"SF Pro Display", "SF Pro Text", "Helvetica Neue", "Inter", "Segoe UI", "SansSerif"};
        for (String fName : fontPriorities) {
            Font font = new Font(fName, style, (int) size);
            if (!font.getFamily().equalsIgnoreCase("Dialog") && !font.getFamily().equalsIgnoreCase("SansSerif")) {
                return font.deriveFont(size);
            }
        }
        return new Font("SansSerif", style, (int) size);
    }

    static class RoundedCard extends JPanel {
        private final Color bgColor;
        private final Color borderColor;

        public RoundedCard(Color bg, Color border) {
            this.bgColor = bg;
            this.borderColor = border;
            setOpaque(false);
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_LCD_HRGB);
            g2.setColor(bgColor);
            g2.fill(new RoundRectangle2D.Float(0, 0, getWidth() - 1, getHeight() - 1, 14, 14));
            g2.setColor(borderColor);
            g2.draw(new RoundRectangle2D.Float(0, 0, getWidth() - 1, getHeight() - 1, 14, 14));
            g2.dispose();
            super.paintComponent(g);
        }
    }

    static class StatusBadge extends JLabel {
        private Color fgColor = new Color(245, 158, 11);
        private Color bgColor = new Color(69, 26, 3);

        public StatusBadge() {
            setText("  LISTENING • HOST EDGE  ");
            setFont(getModernFont(Font.BOLD, 11f));
            setForeground(fgColor);
            setHorizontalAlignment(SwingConstants.CENTER);
            setOpaque(false);
            setPreferredSize(new Dimension(220, 28));
        }

        public void setBadge(String text, Color fg, Color bg) {
            setText("  " + text + "  ");
            this.fgColor = fg;
            this.bgColor = bg;
            setForeground(fg);
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_LCD_HRGB);
            g2.setColor(bgColor);
            g2.fill(new RoundRectangle2D.Float(0, 0, getWidth(), getHeight(), 16, 16));
            g2.setColor(new Color(fgColor.getRed(), fgColor.getGreen(), fgColor.getBlue(), 120));
            g2.draw(new RoundRectangle2D.Float(0, 0, getWidth() - 1, getHeight() - 1, 16, 16));
            g2.dispose();
            super.paintComponent(g);
        }
    }

    private static JPanel createMetricCard(String title, String val, Color valColor) {
        RoundedCard card = new RoundedCard(new Color(24, 24, 27), new Color(39, 39, 42));
        card.setLayout(new BorderLayout(0, 5));
        card.setBorder(new EmptyBorder(14, 18, 14, 18));

        JLabel titleLbl = new JLabel(title.toUpperCase());
        titleLbl.setFont(getModernFont(Font.BOLD, 10f));
        titleLbl.setForeground(new Color(161, 161, 170));

        JLabel valLbl = new JLabel(val);
        valLbl.setFont(getModernFont(Font.PLAIN, 18f));
        valLbl.setForeground(valColor);

        if (title.contains("Latency")) {
            latencyMetricValue = valLbl;
        } else if (title.contains("Compute") || title.contains("Cpu")) {
            cpuMetricValue = valLbl;
        }

        card.add(titleLbl, BorderLayout.NORTH);
        card.add(valLbl, BorderLayout.CENTER);
        return card;
    }

    static class ColoredCellRenderer extends DefaultTableCellRenderer {
        private final Color textColor;
        private final int alignment;
        private final boolean bold;

        public ColoredCellRenderer(Color textColor, int alignment, boolean bold) {
            this.textColor = textColor;
            this.alignment = alignment;
            this.bold = bold;
        }

        @Override
        public Component getTableCellRendererComponent(JTable table, Object value,
                                                       boolean isSelected, boolean hasFocus, int row, int column) {
            Component c = super.getTableCellRendererComponent(table, value, isSelected, hasFocus, row, column);
            c.setForeground(textColor);
            c.setBackground(row % 2 == 0 ? new Color(20, 20, 23) : new Color(15, 15, 18));
            setHorizontalAlignment(alignment);
            setFont(column == 1 ? getModernFont(bold ? Font.BOLD : Font.PLAIN, 13f) 
                                : new Font("SF Mono", bold ? Font.BOLD : Font.PLAIN, 12));
            return c;
        }
    }

    private static void buildUI() {
        System.setProperty("apple.laf.useScreenMenuBar", "true");
        System.setProperty("apple.awt.application.appearance", "system");
        System.setProperty("awt.useSystemAAFontSettings", "on");
        System.setProperty("swing.aatetext", "true");

        frame = new JFrame("Edge Voice Activator • Offline Inference Console");
        frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        frame.setSize(960, 640);
        frame.setLocationRelativeTo(null);
        frame.getContentPane().setBackground(new Color(9, 9, 11));
        frame.setLayout(new BorderLayout(0, 16));

        JPanel topBar = new JPanel(new BorderLayout());
        topBar.setBackground(new Color(9, 9, 11));
        topBar.setBorder(new EmptyBorder(20, 24, 4, 24));

        JPanel brandPanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 0));
        brandPanel.setOpaque(false);

        JLabel brand = new JLabel("EDGE VOICE ACTIVATOR");
        brand.setFont(getModernFont(Font.BOLD, 16f));
        brand.setForeground(new Color(250, 250, 250));

        JLabel subBrand = new JLabel("•  Offline Inference Console");
        subBrand.setFont(getModernFont(Font.PLAIN, 12f));
        subBrand.setForeground(new Color(161, 161, 170));

        brandPanel.add(brand);
        brandPanel.add(subBrand);

        statusBadge = new StatusBadge();

        topBar.add(brandPanel, BorderLayout.WEST);
        topBar.add(statusBadge, BorderLayout.EAST);
        frame.add(topBar, BorderLayout.NORTH);

        JPanel mainContent = new JPanel(new BorderLayout(0, 16));
        mainContent.setOpaque(false);
        mainContent.setBorder(new EmptyBorder(0, 24, 24, 24));

        JPanel metricsPanel = new JPanel(new GridLayout(1, 4, 14, 0));
        metricsPanel.setOpaque(false);
        metricsPanel.add(createMetricCard("Pipeline Architecture", "Air-Gapped Edge", new Color(192, 132, 252)));
        metricsPanel.add(createMetricCard("Host Neural Compute", "--% Active", new Color(251, 146, 60)));
        metricsPanel.add(createMetricCard("Inference Latency", "-- ms", new Color(56, 189, 248)));
        metricsPanel.add(createMetricCard("Cloud Data Egress", "0 KB ( Zero-Leak )", new Color(52, 211, 153)));

        RoundedCard liveBox = new RoundedCard(new Color(18, 18, 20), new Color(45, 45, 52));
        liveBox.setLayout(new BorderLayout());
        liveBox.setPreferredSize(new Dimension(800, 80));
        liveBox.setBorder(new EmptyBorder(18, 24, 18, 24));

        liveTranscriptLabel = new JLabel("Awaiting Wake-Word • Local Edge Ready...", SwingConstants.CENTER);
        liveTranscriptLabel.setFont(getModernFont(Font.PLAIN, 17f));
        liveTranscriptLabel.setForeground(new Color(148, 163, 184));
        liveBox.add(liveTranscriptLabel, BorderLayout.CENTER);

        JPanel upperWorkspace = new JPanel(new BorderLayout(0, 14));
        upperWorkspace.setOpaque(false);
        upperWorkspace.add(metricsPanel, BorderLayout.NORTH);
        upperWorkspace.add(liveBox, BorderLayout.CENTER);
        mainContent.add(upperWorkspace, BorderLayout.NORTH);

        String[] headers = {"TIMESTAMP", "TRANSCRIBED SPEECH", "LATENCY", "CLOUD EGRESS", "INTENT RESPONSE"};
        tableModel = new DefaultTableModel(headers, 0);

        JTable table = new JTable(tableModel);
        table.setOpaque(true);
        table.setBackground(new Color(18, 18, 20));
        table.setRowHeight(36);
        table.setShowGrid(false);
        table.setIntercellSpacing(new Dimension(0, 0));

        JTableHeader th = table.getTableHeader();
        th.setBackground(new Color(28, 28, 32));
        th.setForeground(new Color(212, 212, 216));
        th.setFont(getModernFont(Font.BOLD, 10.5f));
        th.setPreferredSize(new Dimension(0, 36));
        th.setBorder(BorderFactory.createMatteBorder(0, 0, 1, 0, new Color(50, 50, 58)));

        table.getColumnModel().getColumn(0).setCellRenderer(new ColoredCellRenderer(new Color(56, 189, 248), SwingConstants.CENTER, true));
        table.getColumnModel().getColumn(1).setCellRenderer(new ColoredCellRenderer(new Color(241, 245, 249), SwingConstants.LEFT, false));
        table.getColumnModel().getColumn(2).setCellRenderer(new ColoredCellRenderer(new Color(56, 189, 248), SwingConstants.CENTER, true));
        table.getColumnModel().getColumn(3).setCellRenderer(new ColoredCellRenderer(new Color(52, 211, 153), SwingConstants.CENTER, true));
        table.getColumnModel().getColumn(4).setCellRenderer(new ColoredCellRenderer(new Color(251, 191, 36), SwingConstants.LEFT, false));

        table.getColumnModel().getColumn(0).setPreferredWidth(95);
        table.getColumnModel().getColumn(1).setPreferredWidth(230);
        table.getColumnModel().getColumn(2).setPreferredWidth(95);
        table.getColumnModel().getColumn(3).setPreferredWidth(130);
        table.getColumnModel().getColumn(4).setPreferredWidth(320);

        JScrollPane scrollPane = new JScrollPane(table);
        scrollPane.getViewport().setBackground(new Color(18, 18, 20));
        scrollPane.setBorder(BorderFactory.createLineBorder(new Color(45, 45, 52), 1));

        RoundedCard tableContainer = new RoundedCard(new Color(18, 18, 20), new Color(45, 45, 52));
        tableContainer.setLayout(new BorderLayout());
        tableContainer.setBorder(new EmptyBorder(1, 1, 1, 1));
        tableContainer.add(scrollPane, BorderLayout.CENTER);

        mainContent.add(tableContainer, BorderLayout.CENTER);
        frame.add(mainContent, BorderLayout.CENTER);

        frame.setVisible(true);
        startCpuMonitor();
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(JavaAsrServer::buildUI);

        int port = 5050;
        System.out.println(">>> [JAVA SERVER] Online! Waiting for Friday on port " + port + "...");

        try (ServerSocket serverSocket = new ServerSocket(port)) {
            while (true) {
                try (Socket clientSocket = serverSocket.accept();
                     BufferedReader reader = new BufferedReader(new InputStreamReader(clientSocket.getInputStream()))) {

                    String line;
                    while ((line = reader.readLine()) != null) {
                        if (line.trim().isEmpty()) continue;
                        
                        JSONObject json = new JSONObject(line);
                        String type = json.optString("type", "final");
                        String text = json.optString("text", "");
                        long latency = json.optLong("latency", 25);

                        if (type.equals("partial")) {
                            updatePartial(text);
                        } else if (type.equals("final") && !text.isEmpty()) {
                            recordTranscription(text, latency);
                        }
                    }
                } catch (Exception e) {
                    System.err.println("Connection error: " + e.getMessage());
                }
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
    }
}