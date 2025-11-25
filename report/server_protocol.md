# Conventions
The name for our queues are the same as the name of the entity, for example:
the server "server1" can receive messages by sending messages on the queue named
"server1"

# Declarations
CommItf in;
Topic_t LOGIN, MOVE, LOGOUT, NOTIFY_LOGOUT, ASK_FOR_PLAYERS, UPDATE_PLAYERS,
    INVALID_MOVEMENT, CROSS_SERVER_MOVEMENT, VALID_CROSS_SERVER_MOVEMENT,
    INVALID_CROSS_SERVER_MOVEMENT, INVALID_CROSS_SERVER_ARCHITECTURE,
    ADD_PLAYER, LOGIN_ERROR, LOGIN_SUCCES SWITCH_SERVER, SWITCH_CHIEF;
Data_t ByteArray
Message_t <Topic_t, Data_t>;
Tuple_t (x, y);

// The list of the players currently handled in the server's node
players = <String, Point>[];
// The current server architecture, mapping the server node names with the
// positions that it handle
serverArch = <String, Point[]>[];

# Server Rules
// handle a LOGIN topic
in ? <LOGIN, d> =>
    player = d,
    pos = randomFreePos(),
    if (pos):
        players.set(<player, pos>),
        player ! <LOGIN_SUCCES, in>,
        player ! <UPDATE_SERVER_ARCHITECTURE, serverArch>,
        broadcastServers(<ASK_FOR_PLAYERS, in>),
        broadcastServers(<UPDATE_PLAYERS, players>),
        broadcastPlayers(<UPDATE_PLAYERS, players>);
    else:
        player ! <LOGIN_ERROR, null>;

// handle a MOVE topic
in ? <MOVE, d> =>
    move = d,
    player = move.getPlayer(),
    currPos = players[player],
    newPos = computePos(currPos, move.getDir()),
    currServerArea = serverArch[in],
    if (newPos in currServerArea):
        // movement handled by the current node
        if (newPoint in players.getValues()):
            // already a player on the desired position
            player ! <INVALID_MOVEMENT, null>;
        else:
            // the desired position is available
            players.set(<player, newPos>),
            aroundPos = getArroundPlayerPos(player),
            for pos in aroundPos:
                if pos in currServerArea:
                    // near position in current node
                    if pos in players:
                        // there is a player arround the moving one
                        aroundPlayer = findPlayerAtPos(pos),
                        player ! <HELLO, (player, aroundPlayer)>,
                        aroundPlayer ! <HELLO, (player, aroundPlayer)>,
                else:
                    nextNode = getNodeFromPos(pos),
                    if (nextNode):
                        // pos is handled by another node
                        crossServerMove = crossServerMovement(in, nextNode,
                            player, pos),
                        nextNode ! <CROSS_SERVER_HELLO, crossServerMove>,
            broadcastServers(<UPDATE_PLAYERS, players>),
            broadcastPlayers(<UPDATE_PLAYERS, players>);
    else:
        // movement getting the player out of the node scope
        nextNode = getNodeFromPos(newPos),
        if (newServer):
            // player movement getting in another server
            crossServerMove = crossServerMovement(in, nextNode, player, newPos),
            nextNode ! <CROSS_SERVER_MOVEMENT, crossServerMove>;
        else:
            // player movement getting out of bounds
            player ! <INVALID_MOVEMENT, null>;

// handle a HELLO topic
in ? <HELLO, d> =>
    broadcastPlayers(d);

// handle a LOGOUT topic
in ? <LOGOUT, d> =>
    player = d,
    players.remove(player),
    broadcastPlayers(<NOTIFY_LOGOUT, player>),
    broadcastServers(<NOTIFY_LOGOUT, player>);

// handle a NOTIFY_LOGOUT topic
in ? <NOTIFY_LOGOUT, d> =>
    player = d,
    players.remove(player),
    broadcastPlayers(<NOTIFY_LOGOUT, d>);

// handle a ASK_FOR_PLAYERS topic
in ? <ASK_FOR_PLAYERS, d> =>
    queue = d,
    queue ! <UPDATE_PLAYERS, playerList()>;

// handle a UPDATE_PLAYERS topic
in ? <UPDATE_PLAYERS, d> =>
    broadcastPlayers(<UPATE_PLAYERS, d>);

// handle a CROSS_SERVER_MOVEMENT
in ? <CROSS_SERVER_MOVEMENT, d> =>
    crossServerMove = d,
    currServerArea = serverArch[in],
    newPos = crossServerMove.newPos,
    fromServer = crossServerMove.fromServer,
    toServer = crossServerMove.toServer,
    if newPos in currServerArea:
        if newPos in players:
            // the wanted position is already taken by another player
            fromServer ! <INVALID_CROSS_SERVER_MOVEMENT, crossServerMove>;
        else:
            // the wanted position is available
            players.set(<player, newPos>),
            aroundPos = getArroundPlayerPos(player),
            for pos in aroundPos:
                if pos in players:
                    // near position handle a player
                    aroundPlayer = findPlayerAtPos(pos),
                    toServer ! <HELLO, (player, aroundPlayer)>,
                    aroundPlayer ! <HELLO, (player, aroundPlayer)>,
            fromServer ! <VALID_CROSS_SERVER_MOVEMENT, crossServerMove>,
            player ! <VALID_CROSS_SERVER_MOVEMENT, crossServerMove>,
            broadcastServers(<UPDATE_PLAYERS, players>),
            broadcastPlayers(<UPDATE_PLAYERS, players>);
    else:
        // the node doesn't handle the desired position
        fromServer ! <INVALID_CROSS_SERVER_MOVEMENT, crossServerMove>;

//handle a CROSS_SERVER_HELLO topic
in ? <CROSS_SERVER_HELLO, d> =>
    crossServerMove = d,
    newPos = crossServerMove.newPos,
    fromServer = crossServerMove.fromServer,
    if newPos in players:
        player = crossServerMove.player,
        aroundPlayer = findPlayerAtPos(newPos),
        fromServer ! <HELLO, (player, aroundPlayer)>,
        aroundPlayer ! <HELLO, (player, aroundPlayer)>;

// handle a VALID_CROSS_SERVER_MOVEMENT topic
in ? <VALID_CROSS_SERVER_MOVEMENT, d> =>
    crossServerMove= d,
    removePlayer(crossServerMove.player;

// handle a INVALID_CROSS_SERVER_MOVEMENT topic
in ? <INVALID_CROSS_SERVER_MOVEMENT, d> =>
    crossServerMove = d,
    crossServerMove.player ! <INVALID_MOVEMENT, null>;

// handle a UPDATE_SERVER_ARCHITECTURE topic
in ? <UPDATE_SERVER_ARCHITECTURE, d> =>
    serverArch = d,
    currServerArea = serverArch[in],
    broadcastPlayers(d),
    playersToRemove = getPlayersToRemove(),
    for p in playersToRemove:
        pos = players[p],
        nextNode = getNodeFromPos(pos),
        nextNode ! <ADD_PLAYER, (p, pos)>,
        p ! <SWITCH_SERVER, nextNode>,
        players.remove(p);

// handle a ADD_PLAYER topic
in ? <ADD_PLAYER, d> =>
    player, position = d
    player.set(<player, position);

//handle a SWITCH_CHIEF topic
in ? <SWITCH_CHIEF, d> =>
    getting the current chief server cells/players
    becomming the chief node until it dies
