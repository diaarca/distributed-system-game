package RabbitMQ.game;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import com.rabbitmq.client.Channel;
import com.rabbitmq.client.Connection;
import com.rabbitmq.client.ConnectionFactory;
import com.rabbitmq.client.DeliverCallback;

public class Server {

    static String chiefConsumerTag;
    static final String CHIEF_QUEUE = "LOGIN_QUEUE";
    static String receive_queue;
    static Map<String, Point> players;
    static Connection connection;
    static Channel channel;
    static DeliverCallback chiefCallback;
    static Map<String, Set<Point>> serverArchitecure; // Updated to use Set<Point>
    static boolean isChief = false;

    static void broadcastServers(Message msg) {
        for (String queue : serverArchitecure.keySet()) {
            try {
                if (queue.equals(receive_queue)) {
                    continue;
                }
                channel.basicPublish("", queue, null, msg.toByteArray());
            } catch (Exception e) {
                e.printStackTrace();
            }
        }
    }

    static void broadcastPlayers(Message msg) {
        for (Map.Entry<String, Point> entry : players.entrySet()) {
            try {
                channel.basicPublish("", entry.getKey(), null, msg.toByteArray());
            } catch (IOException e) { // Consider the client as disconnected
                handleLogout(new Message(Topic.LOGOUT, entry.getKey()));
            }
        }
    }

    static void handleLogin(Message msg) {
        ArrayList<Point> freePosition = new ArrayList<>();
        Set<Point> currentServerArea = serverArchitecure.get(receive_queue);
        for (Point point : currentServerArea) {
            if (!players.containsValue(point)) {
                freePosition.add(point);
            }
        }
        if (freePosition.isEmpty()) {
            sendMessage((String) msg.getData(), new Message(Topic.LOGIN_ERROR, receive_queue));
            System.out.println("No more space for new player");
            return;
        }
        int index = (int) (Math.random() * freePosition.size());
        Point position = freePosition.get(index);
        players.put((String) msg.getData(), position);
        System.out.println("New player: " + msg.getData() + " at position: " + position.getX() + ", " + position.getY());
        sendMessage((String) msg.getData(), new Message(Topic.LOGIN_SUCCESS, receive_queue));
        sendMessage((String) msg.getData(), new Message(Topic.UPDATE_SERVER_ARCHITECTURE, serverArchitecure));
        broadcastServers(new Message(Topic.ASK_FOR_PLAYERS, receive_queue));
        broadcastServers(new Message(Topic.UPDATE_PLAYERS, players));
        broadcastPlayers(new Message(Topic.UPDATE_PLAYERS, players));
    }

    static void handleAskForPlayers(Message msg) {
        String queue = (String) msg.getData();
        try {
            channel.basicPublish("", queue, null, new Message(Topic.UPDATE_PLAYERS, players).toByteArray());
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    static void sendMessage(String queue, Message msg) {
        try {
            channel.basicPublish("", queue, null, msg.toByteArray());
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    static void handleLogout(Message msg) {
        String clientQueue = (String) msg.getData();
        players.remove(clientQueue);
        broadcastPlayers(new Message(Topic.NOTIFY_LOGOUT, clientQueue));
        broadcastServers(new Message(Topic.NOTIFY_LOGOUT, clientQueue));
    }

    static void handleNotifyLogout(Message msg) {
        String clientQueue = (String) msg.getData();
        players.remove(clientQueue);
        broadcastPlayers(msg);
    }

    static void handleMove(Message msg) {
        Movement movement = (Movement) msg.getData();
        Point point = players.get(movement.getPlayer());
        if (point == null) {
            return;
        }
        Point newPoint = new Point(point.getX(), point.getY());
        switch (movement.getDirection()) {
            case 'U' -> newPoint.setY(point.getY() - 1);
            case 'D' -> newPoint.setY(point.getY() + 1);
            case 'L' -> newPoint.setX(point.getX() - 1);
            case 'R' -> newPoint.setX(point.getX() + 1);
            default -> {
                // invalid movement
                return;
            }
        }
        Set<Point> currentServerArea = serverArchitecure.get(receive_queue);
        if (!currentServerArea.contains(newPoint)) { // inter-server movement
            String nextServer = findServerFromPoint(newPoint);
            if (nextServer == null) { // out of bounds
                sendMessage(movement.getPlayer(), new Message(Topic.INVALID_MOVEMENT, null));
            } else {
                CrossServerMovement crossServerMovement = new CrossServerMovement(receive_queue, nextServer,
                        movement.getPlayer(), newPoint);
                sendMessage(nextServer, new Message(Topic.CROSS_SERVER_MOVEMENT, crossServerMovement));
            }
        } else if (players.containsValue(newPoint)) { // verify collision
            sendMessage(movement.getPlayer(), new Message(Topic.INVALID_MOVEMENT, null));
        } else {
            players.put(movement.getPlayer(), newPoint);
            ArrayList<Point> pointsAround = new ArrayList<>();
            pointsAround.add(new Point(newPoint.getX(), newPoint.getY() - 1));
            pointsAround.add(new Point(newPoint.getX(), newPoint.getY() + 1));
            pointsAround.add(new Point(newPoint.getX() - 1, newPoint.getY()));
            pointsAround.add(new Point(newPoint.getX() + 1, newPoint.getY()));
            for (Point point_ : pointsAround) {
                if (!currentServerArea.contains(point_)) {
                    String otherServer = findServerFromPoint(point_);
                    if (otherServer != null) {
                        CrossServerMovement hello = new CrossServerMovement(receive_queue, otherServer, movement.getPlayer(), point_);
                        sendMessage(otherServer, new Message(Topic.CROSS_SERVER_HELLO, hello));
                    }
                } else if (players.containsValue(point_)) {
                    String player1 = movement.getPlayer();
                    String player2 = findPlayerAtPoint(point_);
                    if (player2 != null) {
                        sendMessage(player1, new Message(Topic.HELLO, new Tuple<>(player1, player2)));
                        sendMessage(player2, new Message(Topic.HELLO, new Tuple<>(player1, player2)));
                    }
                }
            }
            broadcastServers(new Message(Topic.UPDATE_PLAYERS, players));
            broadcastPlayers(new Message(Topic.UPDATE_PLAYERS, players));
        }
    }

    static String findPlayerAtPoint(Point point) {
        for (Map.Entry<String, Point> entry : players.entrySet()) {
            if (entry.getValue().equals(point)) {
                return entry.getKey();
            }
        }
        return null;
    }

    static void handleCrossServerHello(Message msg) {
        CrossServerMovement crossServerMovement = (CrossServerMovement) msg.getData();
        Point point = crossServerMovement.getNextPosition();

        if (players.containsValue(point)) {
            String player1 = crossServerMovement.getPlayer();
            String player2 = findPlayerAtPoint(point);
            if (player2 != null) {
                sendMessage(crossServerMovement.getFromServer(), new Message(Topic.HELLO, new Tuple<>(player1, player2)));
                sendMessage(player2, new Message(Topic.HELLO, new Tuple<>(player1, player2)));
            }
        }
    }

    static void handleCrossServerMovement(Message msg) {
        CrossServerMovement crossServerMovement = (CrossServerMovement) msg.getData();
        Set<Point> currentServerArea = serverArchitecure.get(receive_queue);
        if (!currentServerArea.contains(crossServerMovement.getNextPosition())) {
            sendMessage(crossServerMovement.getFromServer(), new Message(Topic.INVALID_CROSS_SERVER_MOVEMENT, crossServerMovement));
        } else if (players.containsValue(crossServerMovement.getNextPosition())) {
            sendMessage(crossServerMovement.getFromServer(), new Message(Topic.INVALID_CROSS_SERVER_MOVEMENT, crossServerMovement));
        } else {
            Point newPoint = crossServerMovement.getNextPosition();
            players.put(crossServerMovement.getPlayer(), newPoint);

 
            sendMessage(crossServerMovement.getFromServer(), new Message(Topic.VALID_CROSS_SERVER_MOVEMENT, crossServerMovement));
            sendMessage(crossServerMovement.getPlayer(), new Message(Topic.VALID_CROSS_SERVER_MOVEMENT, crossServerMovement));
            broadcastServers(new Message(Topic.UPDATE_PLAYERS, players));
            broadcastPlayers(new Message(Topic.UPDATE_PLAYERS, players));
            ArrayList<Point> pointsAround = new ArrayList<>();
            pointsAround.add(new Point(newPoint.getX(), newPoint.getY() - 1));
            pointsAround.add(new Point(newPoint.getX(), newPoint.getY() + 1));
            pointsAround.add(new Point(newPoint.getX() - 1, newPoint.getY()));
            pointsAround.add(new Point(newPoint.getX() + 1, newPoint.getY()));
            for (Point point_ : pointsAround) {
                if (!currentServerArea.contains(point_)) {
                    String otherServer = findServerFromPoint(point_);
                    if (otherServer != null) {
                        CrossServerMovement hello = new CrossServerMovement(receive_queue, otherServer, crossServerMovement.getPlayer(), point_);
                        sendMessage(otherServer, new Message(Topic.CROSS_SERVER_HELLO, hello));
                    }
                } else if (players.containsValue(point_)) {
                    String player1 = crossServerMovement.getPlayer();
                    String player2 = findPlayerAtPoint(point_);
                    if (player2 != null) {
                        sendMessage(player1, new Message(Topic.HELLO, new Tuple<>(player1, player2)));
                        sendMessage(player2, new Message(Topic.HELLO, new Tuple<>(player1, player2)));
                    }
                }
            }
        }
    }

    static void handleServerArchitectureUpdate(Message msg) {
        serverArchitecure = (Map<String, Set<Point>>) msg.getData();
        Set<Point> currentServerArea = serverArchitecure.get(receive_queue);
        broadcastPlayers(msg); // update players architecture printing

        ArrayList<String> playersToRemove = new ArrayList<>();
        for (Map.Entry<String, Point> entry : players.entrySet()) {
            if (!currentServerArea.contains(entry.getValue())) {
                String newServer = findServerFromPoint(entry.getValue());
                if (newServer == null) {
                    System.out.println("No server found for player " + entry.getKey());
                    continue;
                }
                sendMessage(newServer, new Message(Topic.ADD_PLAYER, new Tuple<>(entry.getKey(), entry.getValue())));
                sendMessage(entry.getKey(), new Message(Topic.SWITCH_SERVER, newServer));
                playersToRemove.add(entry.getKey());
            }
        }
        for (String player : playersToRemove) {
            players.remove(player);
        }
    }

    static String findServerFromPoint(Point point) {
        for (Map.Entry<String, Set<Point>> entry : serverArchitecure.entrySet()) {
            if (entry.getValue().contains(point)) {
                return entry.getKey();
            }
        }
        return null;
    }

    public static void main(String[] argv) throws Exception {
        ConnectionFactory factory = new ConnectionFactory();
        factory.setHost("localhost");
        connection = factory.newConnection();
        channel = connection.createChannel();
        channel.confirmSelect();
        players = new HashMap<>();

        if (argv.length == 1 && argv[0].equals("chief")) {
            startServer(true);
        } else if (argv.length == 0) {
            startServer(false);
        } else {
            System.err.println("Usage: java -jar ... [chief]");
            System.exit(1);
        }

        System.out.println("Receive Queue: " + receive_queue);
        System.out.println(" [*] Waiting for messages. To exit press CTRL+C");
        DeliverCallback deliverCallback;
        deliverCallback = (var consumerTag, var delivery) -> {
            Message msg = Message.fromByteArray(delivery.getBody());
            if (msg.getTopic() != Topic.UPDATE_PLAYERS) {
                System.out.println("[" + receive_queue + "] Received: " + msg.getTopic());
            }
            switch (msg.getTopic()) {
                case LOGIN ->
                    handleLogin(msg);
                case MOVE ->
                    handleMove(msg);
                case LOGOUT ->
                    handleLogout(msg);
                case NOTIFY_LOGOUT ->
                    handleNotifyLogout(msg);
                case ASK_FOR_PLAYERS ->
                    handleAskForPlayers(msg);
                case UPDATE_PLAYERS ->
                    broadcastPlayers(msg);
                case CROSS_SERVER_MOVEMENT ->
                    handleCrossServerMovement(msg);
                case CROSS_SERVER_HELLO ->
                    handleCrossServerHello(msg);
                case VALID_CROSS_SERVER_MOVEMENT -> {
                    CrossServerMovement csm = (CrossServerMovement) msg.getData();
                    players.remove(csm.getPlayer());
                }
                case INVALID_CROSS_SERVER_MOVEMENT -> {
                    CrossServerMovement csm = (CrossServerMovement) msg.getData();
                    sendMessage(csm.getPlayer(), new Message(Topic.INVALID_MOVEMENT, null));
                }
                case UPDATE_SERVER_ARCHITECTURE -> {
                    handleServerArchitectureUpdate(msg);
                }
                case ADD_PLAYER -> {
                    Tuple<String, Point> data = (Tuple<String, Point>) msg.getData();
                    players.put(data.x, data.y);
                }
                case SWITCH_CHIEF -> {
                    isChief = true;
                    channel.queueDeclare(CHIEF_QUEUE, false, false, true, null);
                    chiefConsumerTag = channel.basicConsume(CHIEF_QUEUE, false, chiefCallback, chiefConsumerTag -> {
                    });
                    handleServerStop(msg);
                }
                case HELLO -> {
                    System.out.println("HELLO");
                    broadcastPlayers(msg);
                }
            }
        };

        channel.basicConsume(receive_queue, false, deliverCallback, consumerTag -> {
        });

        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            try {
                if (isChief) {
                    // Select a new chief server
                    String newChief = null;
                    for (String server : serverArchitecure.keySet()) {
                        if (!server.equals(receive_queue)) {
                            newChief = server;
                            break;
                        }
                    }
                    channel.basicCancel(chiefConsumerTag);
                    if (newChief != null) {
                        // Notify the new chief
                        sendMessage(newChief, new Message(Topic.SWITCH_CHIEF, new Tuple<>(receive_queue, players)));
                        System.out.println("New chief set: " + newChief);
                    } else {
                        broadcastPlayers(new Message(Topic.SWITCH_SERVER, null));
                        System.out.println("No other servers available to become the new chief.");
                    }
                } else {
                    // Notify the chief queue about the server shutdown
                    sendMessage(CHIEF_QUEUE, new Message(Topic.STOP_SERVER, new Tuple<>(receive_queue, players)));
                }


                // Close the channel and connection
                if (channel.isOpen()) {
                    channel.waitForConfirmsOrDie(5000);
                    channel.close();
                }
                if (connection.isOpen()) {
                    connection.close();
                }
            } catch (Exception e) {
                e.printStackTrace();
            }
        }));
    }

    public static void handleServerStart(Message msg) {
        System.out.println("Starting server");
        String newServerName = (String) msg.getData();
        // Find the largest server area to split
        String largestServer = null;
        int maxSize = 0;
        for (Map.Entry<String, Set<Point>> entry : serverArchitecure.entrySet()) {
            if (entry.getValue().size() > maxSize) {
                maxSize = entry.getValue().size();
                largestServer = entry.getKey();
            }
        }
        if (largestServer == null) {
            System.out.println("No more space to split the server");
            return;
        }
        Set<Point> largestArea = serverArchitecure.get(largestServer);

        // Determine the bounds of the largest rectangle
        int minX = Integer.MAX_VALUE, maxX = Integer.MIN_VALUE;
        int minY = Integer.MAX_VALUE, maxY = Integer.MIN_VALUE;
        for (Point p : largestArea) {
            minX = Math.min(minX, p.getX());
            maxX = Math.max(maxX, p.getX());
            minY = Math.min(minY, p.getY());
            maxY = Math.max(maxY, p.getY());
        }

        // Split along the larger side
        Set<Point> newServerArea = new HashSet<>();
        Set<Point> updatedArea = new HashSet<>();
        if ((maxX - minX) > (maxY - minY)) { // Split horizontally
            int midX = (minX + maxX) / 2;
            for (Point p : largestArea) {
                if (p.getX() <= midX) {
                    updatedArea.add(p);
                } else {
                    newServerArea.add(p);
                }
            }
        } else { // Split vertically
            int midY = (minY + maxY) / 2;
            for (Point p : largestArea) {
                if (p.getY() <= midY) {
                    updatedArea.add(p);
                } else {
                    newServerArea.add(p);
                }
            }
        }

        // Update the server architecture
        serverArchitecure.put(newServerName, newServerArea);
        serverArchitecure.put(largestServer, updatedArea);
        sendMessage(receive_queue, new Message(Topic.UPDATE_SERVER_ARCHITECTURE, serverArchitecure));
        broadcastServers(new Message(Topic.UPDATE_SERVER_ARCHITECTURE, serverArchitecure));
    }

    public static void handleServerStop(Message msg) {
        Tuple<String, Map<String, Point>> data = (Tuple<String, Map<String, Point>>) msg.getData();
        String stoppedServer = data.x;
        Map<String, Point> playersToMove = data.y;
        Set<Point> stoppedServerArea = serverArchitecure.get(stoppedServer);
        // Distribute the server area to the server with the smallest area
        String smallestServer = null;
        int minSize = Integer.MAX_VALUE;
        for (Map.Entry<String, Set<Point>> entry : serverArchitecure.entrySet()) {
            if (entry.getValue().size() < minSize && !entry.getKey().equals(stoppedServer)) {
                minSize = entry.getValue().size();
                smallestServer = entry.getKey();
            }
        }
        if (smallestServer == null) {
            System.out.println("No server found to take over the stopped server");
            return;
        }
        System.out.println("stoppedServer: " + stoppedServer);
        System.out.println("smallestServer: " + smallestServer);
        System.out.println("Players to move: " + playersToMove);
        Set<Point> smallestServerArea = serverArchitecure.get(smallestServer);
        // Add the stopped server area to the smallest server
        smallestServerArea.addAll(stoppedServerArea);
        serverArchitecure.put(smallestServer, smallestServerArea);
        serverArchitecure.remove(stoppedServer);
        broadcastServers(new Message(Topic.UPDATE_SERVER_ARCHITECTURE, serverArchitecure));
        sendMessage(receive_queue, new Message(Topic.UPDATE_SERVER_ARCHITECTURE, serverArchitecure));
        // Move the players to the smallest server
        for (Map.Entry<String, Point> entry : playersToMove.entrySet()) {
            String player = entry.getKey();
            Point point = entry.getValue();
            sendMessage(player, new Message(Topic.UPDATE_SERVER_ARCHITECTURE, serverArchitecure));
            sendMessage(player, new Message(Topic.SWITCH_SERVER, smallestServer));
            sendMessage(smallestServer, new Message(Topic.ADD_PLAYER, new Tuple<>(player, point)));
        }
    }

    public static void startServer(boolean chief) throws IOException {
        receive_queue = UUID.randomUUID().toString(); // random queue name
        channel.queueDeclare(receive_queue, false, false, true, null);
        channel.queueDeclare(CHIEF_QUEUE, false, false, true, null);

        chiefCallback = (var chiefConsumerTag, var delivery) -> {
            Message msg = Message.fromByteArray(delivery.getBody());
            System.out.println("Chief Received: " + msg);
            switch (msg.getTopic()) {
                case LOGIN -> {
                    // choose a random server in the server architecture 
                    int index = (int) (Math.random() * serverArchitecure.size());
                    String server = (String) serverArchitecure.keySet().toArray()[index];
                    sendMessage(server, new Message(Topic.LOGIN, msg.getData()));
                }
                case START_SERVER -> {
                    handleServerStart(msg);
                }
                case STOP_SERVER -> {
                    handleServerStop(msg);
                }
            }
        };

        if (chief) {
            isChief = true;
            serverArchitecure = new HashMap<>();
            Set<Point> initialArea = new HashSet<>();
            for (int x = 0; x < 16; x++) {
                for (int y = 0; y < 16; y++) {
                    initialArea.add(new Point(x, y));
                }
            }
            serverArchitecure.put(receive_queue, initialArea);

            chiefConsumerTag = channel.basicConsume(CHIEF_QUEUE, false, chiefCallback, ConsumerTag -> {
            });
        } else {
            sendMessage(CHIEF_QUEUE, new Message(Topic.START_SERVER, receive_queue));
        }
    }
}
