# Declarations
CommItf in, serverQueue;
Topic_t NOTIFY_LOGOUT, UPDATE_PLAYERS, INVALID_MOVEMENT,
    VALID_CROSS_SERVER_MOVEMENT, LOGIN_ERROR, LOGIN_SUCCESS, SWITCH_SERVER,
    UPDATE_ARCHITECTURE;
Data_t ByteArray
Message_t <Topic_t, Data>;

// The list of the players currently handled in the server's node
players = <String, Point>[];
// The current server architecture, mapping the server node names with the
// positions that it handle
serverArch = <String, Point[]>[];

# Client Rules
// handle a LOGIN_ERROR topic
in ? <LOGIN_ERROR, d> =>
    print("Login error"),
    exit(1);

// handle a LOGIN_SUCCESS
in ? <LOGIN_SUCCESS, d> =>
    serverQueue = d;

// handle a UPDATE_PLAYERS topic
in ? <UPDATE_PLAYERS, d> =>
    serverPlayers = d,
    players = serverPlayers,
    displayMap();

// handle a HELLO topic
in ? <HELLO, d> =>
    (player1, player2) = d,
    print(player1 + "says hello to " + player2);

// handle a VALID_CROSS_SERVER_MOVEMENT topic
in ? <VALID_CROSS_SERVER_MOVEMENT, d> =>
    crossServerMove = d,
    serverQueue = crossServerMove.toServer,
    players.set(crossServerMove.player, crossServerMove.newPos)
    displayMap();

// handle a NOTIFY_LOGOUT topic
in ? <NOTIFY_LOGOUT, d> =>
    client = d,
    removePlayer(client),
    displayMap();

// handle a INVALID_MOVEMENT topic
in ? <INVALID_MOVEMENT, d> =>
    print("Invalid movement");

/ handle a SWITCH_SERVER topic
in ? <SWITCH_SERVER, d> =>
    nextNode = d,
    serverQueue = nextNode;

// handle a UPDATE_ARCHITECTURE topic
in ? <UPDATE_ARCHITECTURE, d> =>
    serverArch = d,
    displayMap();
