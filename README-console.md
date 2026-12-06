# Distributed Task Battle System

A timed quiz battle between players on different laptops. Four independent Java services talk over the network with **Socket/ServerSocket** and **Java RMI**.

## Architecture

```
 Laptop 2                         Laptop 1                         Laptop 3 (and more)
+----------------+   socket   +-------------------------+  socket  +------------------+
|  Task Service  | ---------> |  Coordinator / Gateway  | <------> |  Solver Service  |
|  (creates      |  TASK,     |  port 5000              |  TASK,   |  (player: sees   |
|   challenges)  |  ROUND_END |  thread per connection, |  ANSWER, |   tasks, types   |
+----------------+            |  routes messages,       |  RESULT  |   answers)       |
        |                     |  detects disconnects    |          +------------------+
        | RMI                 +-------------------------+
        | registerTask()                  | RMI submitAnswer(), getScoreboard()
        v                                 v
+-----------------------------------------------------------+
|  Score Service (RMI registry 1099, RMI object 1100)       |
|  validates answers, gives points, keeps the scoreboard,   |
|  saves it to scoreboard.txt                               |
+-----------------------------------------------------------+
```

The correct answer goes **only** from the Task Service to the Score Service (RMI). Players never receive it, and the Score Service refuses to reveal it until the task's time is over.

| Service | Package | Network | Threads |
|---|---|---|---|
| Score Service | `score` | RMI server (registry on 1099, object on 1100) | RMI runs every call on its own thread; `ConcurrentHashMap` + `synchronized` keep data safe |
| Gateway | `gateway` | `ServerSocket` on 5000, RMI client | one thread per connection from a cached thread pool, plus a heartbeat thread per connection |
| Task Service | `task` | `Socket` to Gateway, RMI client | main thread runs the game, a listener thread reads Gateway messages |
| Solver Service | `solver` | `Socket` to Gateway | listener thread, keyboard thread, a pool of 4 threads that runs a countdown for every open task |
| shared | `common` | `Message`, `Task`, `ScoreRemote` (RMI interface), `Connection` (Object streams) | |

Messages are `Message` objects sent with `ObjectOutputStream`/`ObjectInputStream` (like the AES-Server and Serializimi exercises).

## Game rules

* Each round the Task Service sends **two tasks that are open at the same time** (the second arrives 4 seconds after the first). Each has its own countdown. A task has an **ID, type, content, points and time limit**.
* Correct answer in time = task points, **+5 bonus** for the first correct answer. Wrong or late = 0. One answer per task.
* After each round everyone sees the correct answer and the scoreboard. At the end the winner is announced.
* Task types: REVERSE (decode a secret message), PALINDROME, PRIME, SORT, WORD_COUNT, ARITHMETIC (network word problems), TRIVIA (Java and networking). 51 fixed questions plus 15 random ones, no repeats in a game. Add your own in `task/TaskFactory.java`.

## How to run (VS Code)

Open the **TaskBattleSystem** folder itself in VS Code (File > Open Folder), not the parent folder.

1. Open `src/Server.java` and click **Run** above `main`. This starts the Score Service, the Gateway and the Task Service as three separate processes, and prints this computer's IP.
2. Open `src/Client.java` and click **Run**. Press Enter for the IP if the server is on the same computer, otherwise type the IP the server printed. Type your name.
3. Run `Client.java` again for a second player (or run it on another laptop).

The game starts by itself 15 seconds after the first player joins, and a new game starts after each one ends.
Type your answer and press Enter. Without a number, the answer goes to the oldest open task. `#7 answer` answers task 7. `quit` leaves.

You can also pick "Server", "Client", "Client 2" or a single service ("1 - Score Service" and so on) in the Run and Debug panel (the configs are in `.vscode/launch.json`).

### Running each service on its own (for the multi-laptop demo)

Every service still has its own `main`, so they are truly independent:

| Service | Main class | Arguments |
|---|---|---|
| Score Service | `score.ScoreService` | `[this laptop IP]` |
| Gateway | `gateway.GatewayService` | `[Score Service IP]` |
| Task Service | `task.TaskService` | `[Gateway IP] [Score IP] [rounds]`, then type `start` |
| Solver (player) | `Client` or `solver.SolverService` | `[Gateway IP] [name]` |

`Server.java` starts the first three for you, each as its **own Java process** (the log shows the PIDs), and shows their logs in one window. They still talk to each other only through the network (socket on port 5000 and RMI on ports 1099 and 1100), never by calling each other's code.

## If it doesn't connect

* Allow Java in **Windows Firewall** (the pop-up on first run, choose Private networks), or open TCP ports 5000, 1099 and 1100.
* Players on other laptops must type the IP that `Server.java` printed, and be on the same Wi-Fi.
* If you run the Score Service alone on another laptop, pass that laptop's own IP as its argument. Without it RMI may tell the others to connect to `127.0.0.1`.
* "Port already in use" (1099 or 1100) means another RMI program (or an old Server) is still running. Stop it and run again.
* Some university Wi-Fi networks block laptop-to-laptop traffic. A phone hotspot works.

## Error handling to show in the demo

* Close a Client window mid-game: the Gateway logs the disconnect, removes the player, and the game continues for the others.
* Turn off Wi-Fi on a player's laptop: after 15 seconds without a PING the Gateway logs `No signal from 'Bob' for 15s` and removes the player. Bob can join again with the same name and gets his points back.
* Join with a name that is taken: `Could not join: The name 'Nisi' is already taken.`, and the client asks for another name.
* Answer after the timer: `Time's up for task #3!`, and a late answer is refused. The server also rejects late or duplicate answers itself (`Too late!`, `You already answered`).
* Type a wrong IP: the client says the server can't be reached instead of crashing.
* Running the services separately: stop the Score Service and players get `ERROR Score Service is offline. Answer not counted.`; stop the Task Service and players get `ERROR Task Service disconnected. Game paused.`
* Restart the Score Service during a game: it loads `scoreboard.txt`, the Gateway and the Task Service reconnect to it, and the game continues with the same points. Answers sent while it is down, and the tasks open at that moment, are lost.
