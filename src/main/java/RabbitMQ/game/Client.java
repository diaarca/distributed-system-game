package RabbitMQ.game;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;

import com.rabbitmq.client.Channel;
import com.rabbitmq.client.Connection;
import com.rabbitmq.client.ConnectionFactory;
import com.rabbitmq.client.DeliverCallback;

public class Client {
    static String receive_queue;
    static String server_queue;
    static Map<String, Point> players;
    static final String CHIEF_QUEUE = "LOGIN_QUEUE";
    static Map<String, Set<Point>> serverArchitecture; // Updated to use Set<Point>
    
    static int onServerBorder(Point p) {
        if (serverArchitecture == null) {
            return -1;
        }
        int index = 0;
        for (Map.Entry<String, Set<Point>> entry : serverArchitecture.entrySet()) {
            Set<Point> serverArea = entry.getValue();
            if (serverArea.contains(p)) {
                // Check if the point is on the border of the server area
                for (Point neighbor : new Point[]{
                        new Point(p.getX() - 1, p.getY()), // Left
                        new Point(p.getX() + 1, p.getY()), // Right
                        new Point(p.getX(), p.getY() - 1), // Up
                        new Point(p.getX(), p.getY() + 1)  // Down
                }) {
                    if (!serverArea.contains(neighbor)) {
                        return index; 
                    }
                }
                return -1;
            }
            index++;
        }
        return -1; 
    }

    static void displayMap() {
        System.out.println("Currently connected to server: " + server_queue);
        for (int j = 0; j < 16; j++) {
            for (int i = 0; i < 16; i++) {
                Point currentPoint = new Point(i, j);
                if (players.containsValue(currentPoint)) {
                    // Print the first letter of the client name
                    for (Map.Entry<String, Point> entry : players.entrySet()) {
                        if (entry.getValue().equals(currentPoint)) {
                            System.out.print(entry.getKey().charAt(0));
                        }
                    }
                } else {
                    int index = onServerBorder(currentPoint);
                    if (index != -1) {
                        System.out.print(index); // Border between server areas
                    } else {
                        System.out.print("."); // Empty space
                    }
                }
            }
            System.out.println();
        }
    }

    @SuppressWarnings("unchecked")
    public static void main(String[] argv) throws Exception {
        players = new HashMap<>();
        ConnectionFactory factory = new ConnectionFactory();
        factory.setHost("localhost");
        final Connection connection = factory.newConnection();
        final Channel channel = connection.createChannel();
        if (argv.length != 1) {
            System.err.println("Usage: java -jar ... <client_name>");
            System.exit(1);
        }
        receive_queue = argv[0];
        channel.queueDeclare(receive_queue, false, false, true, null);
        channel.queueDeclare(CHIEF_QUEUE, false, false, true, null);


        // login and send the client queue name to the server
        Message login = new Message(Topic.LOGIN, argv[0]);
        channel.basicPublish("", CHIEF_QUEUE, null, login.toByteArray());

        // Add shutdown hook to notify server on client disconnect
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

        DeliverCallback deliverCallback;
        deliverCallback = (var consumerTag, var delivery) -> {
            Message msg = Message.fromByteArray(delivery.getBody());
            System.out.println("Received: " + msg);
            switch (msg.getTopic()){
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
                    displayMap();
                }
                case HELLO -> {
                    Tuple<String, String> hello = (Tuple<String, String>) msg.getData();
                    System.out.println(hello.getFirst() + " say hello to " + hello.getSecond());
                }
          
                case VALID_CROSS_SERVER_MOVEMENT -> { // Server switch successful
                    CrossServerMovement csm = (CrossServerMovement) msg.getData();
                    server_queue = csm.getToServer();
                    players.put(csm.getPlayer(), csm.getNextPosition());
                    displayMap();
                }
                case NOTIFY_LOGOUT -> {
                    String clientQueue = (String) msg.getData();
                    players.remove(clientQueue);
                    displayMap();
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
                    displayMap();
                }
                default -> throw new IllegalArgumentException("Unexpected value: " + msg.getTopic());
            }
        };



        channel.basicConsume(receive_queue, false, deliverCallback, consumerTag -> {
        });

        while (server_queue == null){
            Thread.sleep(200);
        }

        // read up, down, right or left from the console and send it to the server
        while (true) {
            // read a line from the console
            String direction = System.console().readLine();
            switch (direction.toUpperCase()) {
                case "EXIT":
                case "QUIT":
                    System.exit(0);
                case "UP":
                case "U":
                case "DOWN":
                case "D":
                case "RIGHT":
                case "R":
                case "LEFT":
                case "L":
                    Movement movement = new Movement(direction.toUpperCase().charAt(0), receive_queue);
                    Message move = new Message(Topic.MOVE, movement);
                    channel.basicPublish("", server_queue, null, move.toByteArray());
                    break;
                default:
                    System.out.println("Invalid direction. Please enter UP, DOWN, RIGHT or LEFT (or EXIT to quit)");
                    break;
            }
        }
    }
}