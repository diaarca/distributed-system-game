# Distributed System Game
This is an university project (in collaboration with [Thomas Civade](https://github.com/Luminosaa) and [Seçkin Yağmur Ergin](https://github.com/xaelxx14)) that aims to implement a simple game using a variable number of server node to handle clients.

## Installation
Requirements:
maven (sudo apt install maven)
RabbitMQ 

Compile:
mvn package 

Run game server:
- chief : java -jar game/target/Server-jar-with-dependencies.jar chief
- normal : java -jar game/target/Server-jar-with-dependencies.jar  

A client can only join the game if there is an active chief server.

Run client:
- graphic : java -jar game/target/GraphicalClient-jar-with-dependencies.jar [player name]
- normal : java -jar game/target/Client-jar-with-dependencies.jar [player name]
