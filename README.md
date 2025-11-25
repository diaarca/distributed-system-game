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

