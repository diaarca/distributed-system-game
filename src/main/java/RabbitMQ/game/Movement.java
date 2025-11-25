package RabbitMQ.game;

import java.io.Serializable;

public class Movement implements  Serializable {
    private char direction;
    private String player;

    public Movement(char direction, String player) {
        this.direction = direction;
        this.player = player;
    }

    public char getDirection() {
        return direction;
    }

    public String getPlayer() {
        return player;
    }

    @Override
    public String toString() {
        return "Movement{direction='" + direction + "', player=" + player + "}";
    }
}