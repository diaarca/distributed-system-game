package RabbitMQ.game;

import java.awt.Color;
import java.awt.GridLayout;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;

import com.rabbitmq.client.Channel;
import com.rabbitmq.client.Connection;
import com.rabbitmq.client.ConnectionFactory;
import com.rabbitmq.client.DeliverCallback;

public class GraphicalClient extends JFrame {
    static Channel channel;
    static String receive_queue;
    static String server_queue;
    static Map<String, Point> players = new HashMap<>();
    static final String CHIEF_QUEUE = "LOGIN_QUEUE";
    static Map<String, Set<Point>> serverArchitecture;
    static Map<String, Color> serverColors = new HashMap<>();
    static JPanel gridPanel;
    private static long lastInputTime = 0;
    static ArrayList<Tuple<Tuple<String, String>, Integer>> helloList = new ArrayList<>();

    public GraphicalClient() {
        setTitle("Graphical Client");
        setSize(680, 700);
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        JPanel contentPanel = new JPanel(null); // absolute positioning
        contentPanel.setPreferredSize(new java.awt.Dimension(600, 600));
        setContentPane(contentPanel);

        gridPanel = new JPanel(new GridLayout(16, 16));
        gridPanel.setBounds(0, 0, 600, 600);
        contentPanel.add(gridPanel);
        addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                if (server_queue == null) {
                    System.err.println("Server queue is not set. Cannot send movement.");
                    return;
                }
                long currentTime = System.currentTimeMillis();
                long timeSinceLastInput = currentTime - lastInputTime;
                if (timeSinceLastInput < 100) { // Limit to 1 input per 100ms
                    return;
                }

                lastInputTime = currentTime;

                char direction = switch (e.getKeyCode()) {
                    case KeyEvent.VK_UP -> 'U';
                    case KeyEvent.VK_DOWN -> 'D';
                    case KeyEvent.VK_LEFT -> 'L';
                    case KeyEvent.VK_RIGHT -> 'R';
                    default -> '\0';
                };
                if (direction != '\0') {
                    try {
                        if (channel == null || !channel.isOpen()) {
                            System.err.println("Channel is closed. Unable to send movement.");
                            return;
                        }
                        Movement movement = new Movement(direction, receive_queue);
                        Message move = new Message(Topic.MOVE, movement);
                        channel.basicPublish("", server_queue, null, move.toByteArray());
                    } catch (Exception ex) {
                        ex.printStackTrace();
                    }
                }
            }
        });
    }

    public static void updateGrid() {
        SwingUtilities.invokeLater(() -> {
            if (gridPanel == null) {
                System.err.println("Grid panel is not initialized yet. Skipping update.");
                return;
            }
            gridPanel.removeAll();
            // Disminish the helloList
            for (int i = 0; i < helloList.size(); i++) {
                Tuple<Tuple<String, String>, Integer> hello = helloList.get(i);
                helloList.set(i, new Tuple<>(hello.getFirst(), hello.getSecond() - 1));
                if (hello.getSecond() <= 0) {
                    System.out.println(hello.getFirst().getFirst() + " say hello to " + hello.getFirst().getSecond()
                            + " (expired)");
                    helloList.remove(i);
                    i--;
                }
            }

            // Assign a color per server name
            for (String server : serverArchitecture.keySet()) {
                if (!serverColors.containsKey(server)) {
                    int hash = server.hashCode();
                    float hue = (hash & 0xFFFFFF) / (float) 0xFFFFFF; // Normalize
                    serverColors.put(server, Color.getHSBColor(hue, 0.8f, 0.8f));
                }
            }

            for (int j = 0; j < 16; j++) {
                for (int i = 0; i < 16; i++) {
                    Point currentPoint = new Point(i, j);
                    JLabel cell = new JLabel("", SwingConstants.CENTER);
                    cell.setOpaque(true);
                    if (players.containsValue(currentPoint)) {
                        for (Map.Entry<String, Point> entry : players.entrySet()) {
                            if (entry.getValue().equals(currentPoint)) {
                                cell.setText(String.valueOf(entry.getKey().charAt(0)));
                                cell.setBackground(Color.WHITE);
                                cell.setForeground(Color.BLACK);
                            }
                        }
                    } else {
                        String server = findServerForPoint(currentPoint);
                        if (server != null) {
                            cell.setBackground(serverColors.getOrDefault(server, Color.GRAY));
                        } else {
                            cell.setBackground(Color.LIGHT_GRAY);
                        }
                    }
                    gridPanel.add(cell);
                }
            }

            // Remove only hello labels without affecting the grid panel
            JPanel parentPanel = (JPanel) gridPanel.getParent();
            for (int i = parentPanel.getComponentCount() - 1; i >= 0; i--) {
                if (parentPanel.getComponent(i) instanceof JLabel) {
                    parentPanel.remove(i);
                }
            }

            for (Tuple<Tuple<String, String>, Integer> hello : helloList) {
                Tuple<String, String> helloUsers = hello.getFirst();
                String from = helloUsers.getFirst();
                String to = helloUsers.getSecond();
                Point fromPoint = players.get(from);
                Point toPoint = players.get(to);

                if (fromPoint != null && toPoint != null) {
                    int x = (fromPoint.x + toPoint.x) * gridPanel.getWidth() / 32 - 50; // midpoint of the two players (scaled to grid width)
                    int y = (fromPoint.y + toPoint.y) * gridPanel.getHeight() / 32; // scaled to grid height

                    JLabel helloLabel = new JLabel("Hello!", SwingConstants.CENTER);
                    helloLabel.setBounds(x, y, 150, 30); // Adjusted size and position
                    helloLabel.setForeground(Color.BLACK);
                    helloLabel.setFont(new java.awt.Font("Arial", java.awt.Font.BOLD, 20));

                    parentPanel = (JPanel) gridPanel.getParent();
                    parentPanel.add(helloLabel, 0); // Add at index 0 to ensure it is on top
                }
            }


            parentPanel.revalidate();
            parentPanel.repaint();

            gridPanel.revalidate();
            gridPanel.repaint();
        });
    }

    public static String findServerForPoint(Point point) {
        if (serverArchitecture == null)
            return null;
        for (Map.Entry<String, Set<Point>> entry : serverArchitecture.entrySet()) {
            if (entry.getValue().contains(point)) {
                return entry.getKey();
            }
        }
        return null;
    }

    public static void main(String[] argv) throws Exception {
        if (argv.length != 1) {
            System.err.println("Usage: java -jar ... <client_name>");
            System.exit(1);
        }
        receive_queue = argv[0];

        ConnectionFactory factory = new ConnectionFactory();
        factory.setHost("localhost");
        final Connection connection = factory.newConnection();
        channel = connection.createChannel();
        channel.queueDeclare(receive_queue, false, false, true, null);
        channel.queueDeclare(CHIEF_QUEUE, false, false, true, null);

        // Login and send the client queue name to the server
        Message login = new Message(Topic.LOGIN, argv[0]);
        channel.basicPublish("", CHIEF_QUEUE, null, login.toByteArray());

        DeliverCallback deliverCallback = (consumerTag, delivery) -> {
            try {
                Message msg = Message.fromByteArray(delivery.getBody());
                System.out.println("Received message: " + msg);
                switch (msg.getTopic()) {
                    case LOGIN_ERROR -> {
                        System.out.println("Login error, retry later");
                        System.exit(1);
                    }
                    case LOGIN_SUCCESS -> {
                        server_queue = (String) msg.getData();
                        System.out.println("Connected to server: " + server_queue);
                    }
                    case UPDATE_PLAYERS -> {
                        Map<String, Point> newPlayers = (Map<String, Point>) msg.getData();
                        for (Map.Entry<String, Point> entry : newPlayers.entrySet()) {
                            players.put(entry.getKey(), entry.getValue());
                        }
                    }
                    case HELLO -> {
                        Tuple<String, String> hello = (Tuple<String, String>) msg.getData();
                        helloList.add(new Tuple<>(new Tuple<>(hello.getFirst(), hello.getSecond()), 10));
                        System.out.println(hello.getFirst() + " say hello to " + hello.getSecond());
                    }
                    case VALID_CROSS_SERVER_MOVEMENT -> {
                        CrossServerMovement csm = (CrossServerMovement) msg.getData();
                        server_queue = csm.getToServer();
                        players.put(csm.getPlayer(), csm.getNextPosition());
                    }
                    case NOTIFY_LOGOUT -> {
                        String clientQueue = (String) msg.getData();
                        players.remove(clientQueue);
                    }
                    case INVALID_MOVEMENT -> {
                        System.out.println("Invalid movement");
                    }
                    case SWITCH_SERVER -> {
                        String newServer = (String) msg.getData();
                        if (newServer == null) {
                            System.out.println("No more servers available");
                            System.exit(0);
                        }
                        server_queue = newServer;
                        System.out.println("Switched to server: " + server_queue);
                    }
                    case UPDATE_SERVER_ARCHITECTURE -> {
                        serverArchitecture = (Map<String, Set<Point>>) msg.getData();
                    }
                    default -> throw new IllegalArgumentException("Unexpected value: " + msg.getTopic());
                }
            } catch (Exception e) {
                System.err.println("Error in consumer callback: " + e.getMessage());
                e.printStackTrace();
            }
        };

        channel.basicConsume(receive_queue, true, deliverCallback, consumerTag -> {
        });

        // Launch the graphical client
        SwingUtilities.invokeLater(() -> {
            GraphicalClient client = new GraphicalClient();
            client.setVisible(true);
        });

        // Cleanup resources on application exit
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            try {
                Message logout = new Message(Topic.LOGOUT, receive_queue);
                channel.basicPublish("", server_queue, null, logout.toByteArray());
                channel.close();
                connection.close();
            } catch (Exception e) {
                e.printStackTrace();
            }
        }));

        // Update the grid periodically
        while (true) {
            Thread.sleep(100);
            updateGrid();
        }
    }
}
