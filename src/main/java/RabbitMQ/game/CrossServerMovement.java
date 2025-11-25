package RabbitMQ.game;

import java.io.Serializable;

public class CrossServerMovement implements Serializable {
    private String fromServer;
    private String toServer;
    private String player;
    private Point nextPosition;

    CrossServerMovement(String fromServer, String toServer, String player, Point nextPosition) {
        this.fromServer = fromServer;
        this.toServer = toServer;
        this.player = player;
        this.nextPosition = nextPosition;
    }

    public String getFromServer() {
        return fromServer;
    }

    public String getToServer() {
        return toServer;
    }

    public String getPlayer() {
        return player;
    }

    public Point getNextPosition() {
        return nextPosition;
    }

    @Override
    public boolean equals(Object obj) {
        if (obj == this) {
            return true;
        }
        if (!(obj instanceof CrossServerMovement)) {
            return false;
        }
        CrossServerMovement csm = (CrossServerMovement) obj;
        return fromServer.equals(csm.fromServer) && toServer.equals(csm.toServer) && player.equals(csm.player)
                && nextPosition.equals(csm.nextPosition);
    }

    @Override
    public int hashCode() {
        return fromServer.hashCode() + toServer.hashCode() + player.hashCode() + nextPosition.hashCode();
    }

    @Override
    public String toString() {
        return "CrossServerMovement{fromServer='" + fromServer + "', toServer='" + toServer + "', player='" + player
                + "', nextPosition=" + nextPosition + "}";
    }
}
